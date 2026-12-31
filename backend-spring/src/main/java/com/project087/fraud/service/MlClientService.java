package com.project087.fraud.service;

import com.project087.fraud.entity.TransactionEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MlClientService {

    public record MlPredictResponse(String modelVersion, double mlProbability, List<String> topReasons) {
    }

    private final RestClient restClient;

    public MlClientService(
            @Value("${app.ml.base-url:http://127.0.0.1:8000}") String baseUrl,
            @Value("${app.ml.timeout-ms:500}") int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    public MlPredictResponse predict(TransactionEntity t, String requestId) {
        Map<String, Object> body = new HashMap<>();
        body.put("channel", t.getChannel());
        body.put("amount", t.getAmount());
        body.put("merchant_category", t.getMerchantCategory());
        body.put("hour_of_day", t.getHourOfDay());
        body.put("is_night", t.getIsNight());
        body.put("txn_velocity_1h", t.getTxnVelocity1h());
        body.put("small_txn_count_10m", t.getSmallTxnCount10m());
        body.put("avg_amount_30d", t.getAvgAmount30d());
        body.put("is_new_payee", t.getIsNewPayee());
        body.put("is_new_device", t.getIsNewDevice());
        body.put("is_remote_app", t.getIsRemoteApp());
        body.put("is_prepaid_card", t.getIsPrepaidCard());
        body.put("location_mismatch", t.getLocationMismatch());
        body.put("shared_ip_flag", t.getSharedIpFlag());
        body.put("old_balance", t.getOldBalance());
        body.put("new_balance", t.getNewBalance());
        body.put("recent_inbound_credit", t.getRecentInboundCredit());

        return restClient.post()
                .uri("/predict")
                .header("X-Request-Id", requestId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(MlPredictResponse.class);
    }

    public boolean isHealthy() {
        try {
            Map<?, ?> resp = restClient.get()
                    .uri("/health")
                    .retrieve()
                    .body(Map.class);
            return resp != null && "UP".equals(resp.get("status"));
        } catch (Exception e) {
            return false;
        }
    }
}
