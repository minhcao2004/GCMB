ALTER TABLE gcmb.cash_drawer_remittance ADD COLUMN source_business_date date;

COMMENT ON COLUMN gcmb.cash_drawer_remittance.source_business_date IS
    'Ngày nguồn tiền đã kết thúc. occurred_at là thời điểm tiền thực sự rời két. Phiếu cũ có thể không có ngày nguồn.';
