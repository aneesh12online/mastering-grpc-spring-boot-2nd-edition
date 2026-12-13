INSERT INTO products (name, description, price_cents, category, created_at) VALUES
  ('Mechanical Keyboard', 'Hot-swappable 75% layout', 12900, 'peripherals', CURRENT_TIMESTAMP),
  ('USB-C Hub', '7-in-1 hub with HDMI', 4500, 'peripherals', CURRENT_TIMESTAMP),
  ('Notebook A5', 'Dotted, 120 pages', 900, 'stationery', CURRENT_TIMESTAMP);

INSERT INTO reviews (product_id, rating, comment) VALUES
  (1, 5, 'Solid build'),
  (1, 3, 'Loud switches'),
  (2, 4, 'Works with my laptop');
