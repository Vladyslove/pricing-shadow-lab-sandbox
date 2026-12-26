package com.lab.pricing.workflow;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;

@Component
public class WorkflowPayloadFingerprint {

    private final ObjectMapper objectMapper;

    public WorkflowPayloadFingerprint(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    }

    public CanonicalPayload canonicalize(String workflowType, int schemaVersion, JsonNode payload) {
        Objects.requireNonNull(workflowType, "workflowType must not be null");
        Objects.requireNonNull(payload, "payload must not be null");

        Object canonicalPayload = objectMapper.convertValue(payload, Object.class);
        Map<String, Object> fingerprintInput = new TreeMap<>();
        fingerprintInput.put("workflowType", workflowType);
        fingerprintInput.put("schemaVersion", schemaVersion);
        fingerprintInput.put("payload", canonicalPayload);

        try {
            byte[] canonicalPayloadBytes = writeCanonical(canonicalPayload);
            byte[] fingerprintBytes = writeCanonical(fingerprintInput);
            String fingerprint =
                    HexFormat.of().formatHex(
                            MessageDigest.getInstance("SHA-256").digest(fingerprintBytes));
            return new CanonicalPayload(
                    new String(canonicalPayloadBytes, java.nio.charset.StandardCharsets.UTF_8),
                    fingerprint);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Workflow payload could not be canonicalized.",
                    exception);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private byte[] writeCanonical(Object value) throws JacksonException {
        return objectMapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .writeValueAsBytes(value);
    }

    public record CanonicalPayload(String payloadJson, String fingerprint) {
        public CanonicalPayload {
            Objects.requireNonNull(payloadJson, "payloadJson must not be null");
            Objects.requireNonNull(fingerprint, "fingerprint must not be null");
        }
    }
}
