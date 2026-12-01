ALTER TABLE gcmb.asset_repair ADD COLUMN asset_condition varchar(20)
    CHECK (asset_condition IN ('IN_USE','REPAIRING'));
