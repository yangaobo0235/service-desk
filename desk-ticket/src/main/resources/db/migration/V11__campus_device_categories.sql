ALTER TABLE it_product_model DROP CHECK ck_it_product_model__category,
  ADD CONSTRAINT ck_it_product_model__category CHECK (category IN ('COMPUTER','DISPLAY','AV_CONTROLLER','AUDIO','PERIPHERAL','NETWORK_DEVICE'));
ALTER TABLE it_device ADD INDEX idx_device_station(room_id,status,station_code,id);
