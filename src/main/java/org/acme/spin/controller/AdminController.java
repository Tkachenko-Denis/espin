package org.acme.spin.controller;

import org.acme.spin.domain.ProductView;
import org.acme.spin.domain.SpinView;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/internal/admin")
public class AdminController {

    private final NamedParameterJdbcTemplate jdbc;

    public AdminController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // --- products -------------------------------------------------------------

    @GetMapping("/products")
    public List<ProductView> products() {
        return jdbc.query("""
        SELECT id, cell_index, name, qty, updated_at
        FROM products
        ORDER BY cell_index
        """, (rs, n) -> mapProduct(rs));
    }

    @PutMapping("/products/{cellIndex}/qty")
    public ProductView setQty(@PathVariable("cellIndex") int cellIndex,
                              @RequestParam("qty") int qty) {
        return jdbc.queryForObject("""
      UPDATE products
      SET qty = :qty, updated_at = now()
      WHERE cell_index = :cell
      RETURNING id, cell_index, name, qty, updated_at
      """,
                new MapSqlParameterSource()
                        .addValue("qty", qty)
                        .addValue("cell", cellIndex),
                (rs, n) -> new ProductView(
                        rs.getLong("id"),
                        rs.getInt("cell_index"),
                        rs.getString("name"),
                        rs.getInt("qty"),
                        rs.getObject("updated_at", java.time.OffsetDateTime.class)
                )
        );
    }

    private static ProductView mapProduct(ResultSet rs) throws SQLException {
        return new ProductView(
                rs.getLong("id"),
                rs.getInt("cell_index"),
                rs.getString("name"),
                rs.getInt("qty"),
                rs.getObject("updated_at", OffsetDateTime.class)
        );
    }

    // --- spins ----------------------------------------------------------------

    @GetMapping("/spins")
    public List<SpinView> spins(@RequestParam(name = "limit", defaultValue = "50") int limit) {
        return jdbc.query("""
        SELECT s.id, p.cell_index, p.name AS product_name, s.device_id, s.created_at
        FROM spins s
        JOIN products p ON p.id = s.product_id
        ORDER BY s.created_at DESC
        LIMIT :limit
        """, Map.of("limit", limit),
                (rs, n) -> new SpinView(
                        rs.getObject("id", UUID.class),
                        rs.getInt("cell_index"),
                        rs.getString("product_name"),
                        rs.getString("device_id"),
                        rs.getObject("created_at", OffsetDateTime.class)
                ));
    }
}
