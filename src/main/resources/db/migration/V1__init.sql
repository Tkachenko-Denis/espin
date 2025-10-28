-- Создание таблицы продуктов (ячейки/товары)
CREATE TABLE IF NOT EXISTS products (
                                        id          BIGSERIAL PRIMARY KEY,
                                        cell_index  INT NOT NULL UNIQUE,               -- 0..27 для 28 LED
                                        name        TEXT NOT NULL,
                                        qty         INT  NOT NULL DEFAULT 0 CHECK (qty >= 0),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
    );

-- Индексы для типичных запросов
CREATE INDEX IF NOT EXISTS idx_products_qty ON products (qty);
-- при желании: частичный индекс на "живые" строки
-- CREATE INDEX IF NOT EXISTS idx_products_qty_pos ON products (qty) WHERE qty > 0;

-- Факты "спинов"/выдач (идемпотентность по id)
CREATE TABLE IF NOT EXISTS spins (
    id          UUID PRIMARY KEY,                  -- тот самый X-Idempotency-Key
    product_id  BIGINT NOT NULL REFERENCES products(id),
    device_id   TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
    );

-- Опционально можно запретить удаление products при наличии spins (по умолчанию NO ACTION)
-- В проде обычно записи не удаляют, а "деактивируют" — тут нам это не требуется.
