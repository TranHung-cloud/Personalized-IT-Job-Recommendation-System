"""Check the deployment image using only an isolated, disposable PostgreSQL DB."""

import json
import os
import subprocess
import sys
import tempfile
import time
from pathlib import Path

IMAGE = sys.argv[1] if len(sys.argv) > 1 else 'itjob:local'
PG_IMAGE = 'postgres:17-alpine'
RUN_ID = f'{os.getpid()}-{int(time.time())}'
NETWORK = f'itjob-verify-net-{RUN_ID}'
PG = f'itjob-verify-db-{RUN_ID}'
APP = f'itjob-verify-app-{RUN_ID}'


def docker(*args, check=True):
    result = subprocess.run(['docker', *args], text=True, capture_output=True)
    if check and result.returncode:
        raise RuntimeError(f'docker {args[0]} failed: {result.stderr[-2000:]}')
    return result


def state():
    return json.loads(docker('inspect', '--format', '{{json .State}}', APP).stdout)


def wait_ready():
    for _ in range(150):
        s = state()
        if not s['Running']:
            raise RuntimeError('App exited before readiness: ' + docker('logs', '--tail', '60', APP).stdout)
        result = docker('exec', APP, 'node', '/app/healthcheck.mjs', check=False)
        if result.returncode == 0:
            return
        time.sleep(1)
    raise RuntimeError('App readiness timed out: ' + docker('logs', '--tail', '60', APP).stdout)


def launch(port, ddl):
    env = {
        'DB_URL': f'jdbc:postgresql://{PG}:5432/itjob_smoke',
        'DB_USERNAME': 'itjob_smoke',
        'DB_PASSWORD': 'smoke-only-disposable-password',
        'STORAGE_BUCKET': 'smoke-only-bucket',
        'AWS_ACCESS_KEY_ID': 'smoke-only-key',
        'AWS_SECRET_ACCESS_KEY': 'smoke-only-secret',
        'MAIL_USERNAME': 'smoke@example.invalid',
        'MAIL_PASSWORD': 'smoke-only-password',
        'JWT_SECRET': 'smoke-only-signing-key-at-least-32-characters',
        'EMAIL_VERIFICATION_JWT_SECRET': 'smoke-only-email-key-at-least-32-characters',
        'AUTH_COOKIE_SECURE': 'false',
        'FRONTEND_URL': f'http://localhost:{port}',
        'SPRING_JPA_HIBERNATE_DDL_AUTO': ddl,
    }
    if port != 3000:
        env['SERVER_PORT'] = str(port)
    args = ['run', '-d', '--name', APP, '--network', NETWORK, '--memory', '4g', '--cpus', '1.25']
    for key, value in env.items():
        args += ['-e', f'{key}={value}']
    docker(*args, IMAGE)
    wait_ready()
    script = '''
      const port = process.env.SERVER_PORT || 3000;
      const root = await fetch(`http://127.0.0.1:${port}/`);
      if (root.status !== 200) throw new Error(`Frontend: ${root.status}`);
      const page = await root.text();
      if (!page.includes('<html')) throw new Error('Missing HTML');
      const denied = await fetch(`http://127.0.0.1:${port}/api/profiles/exists`);
      if (denied.status !== 401) throw new Error(`API proxy: ${denied.status}`);
      const login = await fetch(`http://127.0.0.1:${port}/api/accounts/login`, {
        method: 'POST',
        headers: {'content-type': 'application/json', origin: `http://localhost:${port}`},
        body: JSON.stringify({email:'absent@example.invalid', password:'no-such-account'})
      });
      if (login.status !== 401) throw new Error(`Login/CORS/DB query: ${login.status} ${await login.text()}`);
      const fs = await import('node:fs/promises');
      const manifest = JSON.parse(await fs.readFile('/app/frontend/.next/routes-manifest.json', 'utf8'));
      if (!JSON.stringify(manifest.rewrites).includes('http://127.0.0.1:8080/api/')) throw new Error('Missing API rewrite');
      console.log(`FE 200, proxied API 401, login/CORS/DB query checked on public port ${port}`);
    '''
    print(docker('exec', APP, 'node', '--input-type=module', '-e', script).stdout.strip(), flush=True)
    assert docker('exec', APP, 'redis-cli', 'PING').stdout.strip() == 'PONG'
    print('Resources:', docker('stats', '--no-stream', '--format', '{{.MemUsage}} / CPU {{.CPUPerc}}', APP).stdout.strip(), flush=True)


had_pg_image = docker('image', 'inspect', PG_IMAGE, check=False).returncode == 0
network_created = False
temporary = tempfile.TemporaryDirectory(prefix='itjob-image-verify-')
try:
    result = docker('run', '--rm', '--network', 'none', IMAGE, check=False)
    assert result.returncode == 1 and 'Missing environment variables:' in result.stderr
    print('Missing runtime configuration fails clearly before starting services.', flush=True)
    docker('pull', PG_IMAGE)
    docker('network', 'create', '--internal', NETWORK)
    network_created = True
    docker('run', '-d', '--name', PG, '--network', NETWORK,
           '-e', 'POSTGRES_DB=itjob_smoke', '-e', 'POSTGRES_USER=itjob_smoke',
           '-e', 'POSTGRES_PASSWORD=smoke-only-disposable-password', PG_IMAGE)
    for _ in range(60):
        if docker('exec', PG, 'pg_isready', '-U', 'itjob_smoke', check=False).returncode == 0:
            break
        time.sleep(1)
    else:
        raise RuntimeError('Disposable PostgreSQL did not become ready')

    # Schema creation is enabled ONLY against this isolated disposable DB.
    launch(3000, 'create')
    docker('exec', APP, 'redis-cli', 'SHUTDOWN', 'NOSAVE')
    for _ in range(20):
        s = state()
        if not s['Running']:
            assert s['ExitCode'] != 0
            break
        time.sleep(1)
    else:
        raise RuntimeError('App did not stop when Redis exited')
    print('A stopped Redis stops the whole app with failure status.', flush=True)
    docker('rm', '-v', APP)

    # Validate the existing disposable schema using the production behavior.
    launch(3100, 'validate')
    docker('stop', '--time', '15', APP)
    assert state()['ExitCode'] == 0
    print('Alternate Altare SERVER_PORT and graceful shutdown checked.', flush=True)

    jar_path = Path(temporary.name) / 'backend.jar'
    docker('cp', f'{APP}:/app/backend.jar', str(jar_path))
    import zipfile
    with zipfile.ZipFile(jar_path) as jar:
        assert 'BOOT-INF/classes/application-local.properties' not in jar.namelist()
        assert 'BOOT-INF/classes/application-production.properties' in jar.namelist()
    print('Packaged JAR contains production config and excludes local credentials.', flush=True)
finally:
    docker('rm', '-f', '-v', APP, check=False)
    docker('rm', '-f', '-v', PG, check=False)
    if network_created:
        docker('network', 'rm', NETWORK, check=False)
    if not had_pg_image:
        docker('image', 'rm', PG_IMAGE, check=False)
    temporary.cleanup()
