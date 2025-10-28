package org.acme.spin.service;

import org.acme.spin.domain.SpinResult;
import org.acme.spin.domain.exception.DuplicateSpinException;
import org.acme.spin.domain.exception.NoStockException;
import org.acme.spin.repository.SpinRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class SpinServiceImpl implements SpinService {

    private final SpinRepository repo;
    private final Counter spinSuccess;
    private final Counter spinEmpty;
    private final Timer spinTimer;

    public SpinServiceImpl(SpinRepository repo, MeterRegistry meterRegistry) {
        this.repo = repo;
        this.spinSuccess = Counter.builder("spin.success")
                .description("Successful spins (decrement done)").register(meterRegistry);
        this.spinEmpty = Counter.builder("spin.empty")
                .description("Spins when no stock available").register(meterRegistry);
        this.spinTimer = Timer.builder("spin.timer")
                .description("Latency of spin operation").register(meterRegistry);
    }

    /**
     * Одна транзакция: проверка идемпотентности -> выбор+списание (с блокировкой строки)
     * -> запись события спина -> возврат результата.
     */
    @Override
    @Transactional
    public SpinResult spin(UUID spinId, String deviceId) {
        return spinTimer.record(() -> {
            // 1) Идемпотентность
            if (repo.existsSpin(spinId)) {
                throw new DuplicateSpinException("Duplicate spin id: " + spinId);
            }

            // 2) Атомарный выбор и списание qty-=1 с блокировкой выбранной строки
            Map<String, Object> picked = repo.pickAndDecrementOne();
            if (picked == null || picked.isEmpty()) {
                spinEmpty.increment();
                throw new NoStockException("No product with qty>0");
            }

            long productId = ((Number) picked.get("product_id")).longValue();
            int cellIndex = ((Number) picked.get("cell_index")).intValue();
            String name = (String) picked.get("name");
            int qtyAfter = ((Number) picked.get("qty")).intValue();

            // 3) Запись факта спина с тем же UUID (под той же транзакцией)
            repo.insertSpin(spinId, productId, deviceId);

            spinSuccess.increment();
            // 4) Возвращаем доменный результат
            return new SpinResult(spinId, cellIndex, name, qtyAfter);
        });
    }
}
