package com.itjobrecommendation.backend.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class BizNextClient {
    private static final String PAGE = "/tra-cuu-thong-tin-doanh-nghiep/";
    private static final String AJAX = "/wp-admin/admin-ajax.php";
    // Scope to the lookup script, not another WordPress plugin's nonce.
    private static final Pattern NONCE = Pattern.compile(
            "var\\s+ajaxUrl\\s*=\\s*['\"]https://biznext\\.vn/wp-admin/admin-ajax\\.php['\"]\\s*;\\s*var\\s+nonce\\s*=\\s*['\"]([a-zA-Z0-9]+)['\"]");
    private final RestClient client;
    private final ObjectMapper mapper;

    @Autowired
    public BizNextClient(ObjectMapper mapper) {
        this(createClient(), mapper);
    }

    BizNextClient(RestClient client, ObjectMapper mapper) {
        this.client = client;
        this.mapper = mapper;
    }

    private static RestClient createClient() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder().baseUrl("https://biznext.vn").requestFactory(factory).build();
    }

    public CompanyResult lookup(String input) {
        String taxCode = normalizeTaxCode(input);
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                String page = client.get().uri(PAGE).header("Cache-Control", "no-cache").retrieve().body(String.class);
                var matcher = NONCE.matcher(page == null ? "" : page);
                if (!matcher.find()) throw unavailable();
                var body = new LinkedMultiValueMap<String, String>();
                body.add("action", "fpt_search");
                body.add("nonce", matcher.group(1));
                body.add("mst", taxCode.length() == 13 ? taxCode.substring(0, 10) + "-" + taxCode.substring(10) : taxCode);
                String response = client.post().uri(AJAX).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(body).retrieve().body(String.class);
                JsonNode json = mapper.readTree(response == null ? "" : response);
                var data = json.path("data");
                if (!json.path("success").asBoolean(false)) {
                    String message = data.path("message").asText("");
                    if (message.startsWith("Phiên tra cứu đã hết hạn") && attempt == 0) continue;
                    if (message.startsWith("Không tìm thấy kết quả")) {
                        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy công ty với mã số thuế này.");
                    }
                    throw unavailable();
                }
                String name = data.path("tenCongTy").asText("").trim();
                if (!taxCode.equals(normalizeTaxCode(data.path("mst").asText(""))) || name.isBlank() || name.length() > 255) {
                    throw unavailable();
                }
                return new CompanyResult(taxCode, name);
            }
            throw unavailable();
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) throw ex;
            throw unavailable();
        } catch (Exception ex) {
            throw unavailable();
        }
    }

    static String normalizeTaxCode(String value) {
        String code = value == null ? "" : value.trim();
        if (code.matches("[0-9]{10}-[0-9]{3}")) code = code.replace("-", "");
        if (!code.matches("[0-9]{10}([0-9]{3})?")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã số thuế phải gồm 10 số hoặc 13 số.");
        }
        return code;
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa thể tra cứu công ty lúc này. Vui lòng thử lại.");
    }

    public record CompanyResult(String taxCode, String name) {}
}
