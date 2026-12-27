package com.mahesh.devassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class CodeEmbeddingService {

    private static final int DIMS = 128;
    private final ObjectMapper objectMapper;

    public CodeEmbeddingService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public double[] embed(String text) {
        double[] vec = new double[DIMS];
        if (text == null || text.isBlank()) return vec;
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\s]", " ");
        for (String token : cleaned.trim().split("\\s+")) {
            if (token.length() < 2) continue;
            hashInto(vec, "t:" + token, 1.0);
            for (String sub : token.split("_")) {
                if (sub.length() >= 2) hashInto(vec, "s:" + sub, 0.7);
            }
        }
        return normalize(vec);
    }

    public double cosine(double[] a, double[] b) {
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return (na == 0 || nb == 0) ? 0.0 : dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    public String serialize(double[] vec) {
        try {
            return objectMapper.writeValueAsString(vec);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public double[] deserialize(String json) {
        try {
            return objectMapper.readValue(json, double[].class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void hashInto(double[] vec, String feat, double weight) {
        int h = 0x811c9dc5;
        for (byte b : feat.getBytes(StandardCharsets.UTF_8)) {
            h ^= (b & 0xff);
            h *= 0x01000193;
        }
        int idx = Math.floorMod(h, vec.length);
        vec[idx] += (((h >>> 31) == 0) ? 1.0 : -1.0) * weight;
    }

    private double[] normalize(double[] v) {
        double sum = 0;
        for (double x : v) sum += x * x;
        double norm = Math.sqrt(sum);
        if (norm == 0) return v;
        double[] out = new double[v.length];
        for (int i = 0; i < v.length; i++) out[i] = v[i] / norm;
        return out;
    }
}
