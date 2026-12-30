import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  output: "standalone",
  experimental: {
    // Match Spring's multipart request limit when proxying profile uploads.
    proxyClientMaxBodySize: "25mb",
  },
  async rewrites() {
    // Only the combined container sets this; local FE/BE development is unchanged.
    const backend = process.env.BACKEND_INTERNAL_URL?.replace(/\/$/, "");
    return backend
      ? [{ source: "/api/:path*", destination: `${backend}/api/:path*` }]
      : [];
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
