package org.acme.spin.repository;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class SpinRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public SpinRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Проверка идемпотентности по уже записанному spinId. */
    public boolean existsSpin(UUID spinId) {
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(*) FROM spins WHERE id = :id",
                Map.of("id", spinId),
                Integer.class
        );
        return cnt != null && cnt > 0;
    }

    /**
     * Атомарный выбор случайного продукта с qty>0 и списание qty-=1.
     * Возвращает карту с product_id, cell_index, name, qty (после списания) или null, если не найдено.
     */
    public Map<String, Object> pickAndDecrementOne() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
        WITH picked AS (
          SELECT id
          FROM products
          WHERE qty > 0
          ORDER BY random()
          LIMIT 1
          FOR UPDATE SKIP LOCKED
        )
        UPDATE products p
        SET qty = qty - 1,
            updated_at = now()
        FROM picked
        WHERE p.id = picked.id
        RETURNING p.id      AS product_id,
                  p.cell_index,
                  p.name,
                  p.qty
        """, new MapSqlParameterSource());
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** Запись факта спина. */
    public void insertSpin(UUID spinId, long productId, String deviceId) {
        jdbc.update("""
        INSERT INTO spins (id, product_id, device_id)
        VALUES (:id, :product_id, :device_id)
        """, new MapSqlParameterSource()
                .addValue("id", spinId)
                .addValue("product_id", productId)
                .addValue("device_id", deviceId)
        );
    }

    /** Утилита на случай выборки строки продукта по id. */
    public Map<String, Object> findProductById(long productId) {
        try {
            return jdbc.queryForMap("""
          SELECT id, cell_index, name, qty, updated_at
          FROM products
          WHERE id = :id
          """, Map.of("id", productId));
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }
}
