INSERT INTO products (cell_index, name, qty) VALUES
    (0,'Slot-0',5),(1,'Slot-1',5),(2,'Slot-2',5),(3,'Slot-3',5),
    (4,'Slot-4',5),(5,'Slot-5',5),(6,'Slot-6',5),(7,'Slot-7',5),
    (8,'Slot-8',5),(9,'Slot-9',5),(10,'Slot-10',5),(11,'Slot-11',5),
    (12,'Slot-12',5),(13,'Slot-13',5),(14,'Slot-14',5),(15,'Slot-15',5),
    (16,'Slot-16',5),(17,'Slot-17',5),(18,'Slot-18',5),(19,'Slot-19',5),
    (20,'Slot-20',5),(21,'Slot-21',5),(22,'Slot-22',5),(23,'Slot-23',5),
    (24,'Slot-24',5),(25,'Slot-25',5),(26,'Slot-26',5),(27,'Slot-27',5)
    ON CONFLICT (cell_index) DO NOTHING;
