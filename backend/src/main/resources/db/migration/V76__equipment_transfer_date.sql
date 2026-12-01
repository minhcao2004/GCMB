ALTER TABLE gcmb.asset_transfer ADD COLUMN transfer_date date;

UPDATE gcmb.asset_transfer
SET transfer_date = (created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
WHERE transfer_date IS NULL;

COMMENT ON COLUMN gcmb.asset_transfer.transfer_date IS 'Ngày điều chuyển đã chọn. Dữ liệu nhập cũ có thể dùng ngày tạo phiếu tại Việt Nam.';
