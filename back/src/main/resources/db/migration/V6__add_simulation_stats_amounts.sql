ALTER TABLE simulation_stats
    ADD COLUMN max_profit_amount DECIMAL(19, 8) NULL COMMENT '최대 수익 거래 손익 금액';

ALTER TABLE simulation_stats
    ADD COLUMN max_loss_amount DECIMAL(19, 8) NULL COMMENT '최대 손실 거래 손익 금액';
