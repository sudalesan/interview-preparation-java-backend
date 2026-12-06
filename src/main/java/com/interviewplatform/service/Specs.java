package com.interviewplatform.service;

import org.springframework.data.jpa.domain.Specification;

/** Small helpers for building safe, parameterised JPA Specifications (no string concatenated SQL anywhere). */
final class Specs {

    private Specs() {
    }

    static <T> Specification<T> owner(Long userId) {
        return (root, query, cb) -> cb.equal(root.get("userId"), userId);
    }

    static <T> Specification<T> equal(String field, Object value) {
        return (root, query, cb) -> cb.equal(root.get(field), value);
    }

    /** Case-insensitive "contains" on any of the given text fields; LIKE wildcards in the input are escaped. */
    static <T> Specification<T> containsAny(String text, String... fields) {
        String pattern = "%" + escapeLike(text.trim().toLowerCase()) + "%";
        return (root, query, cb) -> {
            jakarta.persistence.criteria.Predicate[] predicates = new jakarta.persistence.criteria.Predicate[fields.length];
            for (int i = 0; i < fields.length; i++) {
                predicates[i] = cb.like(cb.lower(root.<String>get(fields[i])), pattern, '\\');
            }
            return cb.or(predicates);
        };
    }

    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
