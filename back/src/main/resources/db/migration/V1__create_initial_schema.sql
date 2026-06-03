CREATE TABLE users (
                       id BIGINT NOT NULL AUTO_INCREMENT,
                       username VARCHAR(255) NOT NULL,
                       password VARCHAR(255) NOT NULL,
                       nickname VARCHAR(50) NOT NULL,
                       created_at DATETIME(6) NOT NULL,
                       deleted_at DATETIME(6) NULL,
                       CONSTRAINT pk_users PRIMARY KEY (id),
                       CONSTRAINT uk_users_username UNIQUE (username)
);

CREATE TABLE accounts (
                          id BIGINT NOT NULL AUTO_INCREMENT,
                          user_id BIGINT NOT NULL,
                          available_balance DECIMAL(19,8) NOT NULL COMMENT '사용 가능한 USD 잔액',
                          locked_balance DECIMAL(19,8) NOT NULL COMMENT '지정가 주문 등으로 잠긴 증거금',
                          created_at DATETIME(6) NOT NULL,
                          CONSTRAINT pk_accounts PRIMARY KEY (id),
                          CONSTRAINT uk_accounts_user_id UNIQUE (user_id),
                          CONSTRAINT fk_accounts_user_id FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE assets (
                        id BIGINT NOT NULL AUTO_INCREMENT,
                        symbol VARCHAR(20) NOT NULL COMMENT 'BTC, ETH 등 자산 심볼',
                        name VARCHAR(100) NOT NULL COMMENT 'Bitcoin 등 자산명',
                        status VARCHAR(20) NOT NULL COMMENT 'ACTIVE, INACTIVE',
                        created_at DATETIME(6) NOT NULL,
                        deleted_at DATETIME(6) NULL,
                        CONSTRAINT pk_assets PRIMARY KEY (id),
                        CONSTRAINT uk_assets_symbol UNIQUE (symbol)
);

CREATE TABLE simulations (
                             id BIGINT NOT NULL AUTO_INCREMENT,
                             user_id BIGINT NOT NULL,
                             asset_id BIGINT NOT NULL,
                             start_time DATETIME(6) NOT NULL COMMENT '과거 시장 데이터 시작 시각',
                             end_time DATETIME(6) NULL COMMENT '사용자가 종료한 과거 시장 시각',
                             current_tick_time DATETIME(6) NOT NULL COMMENT '현재 진행 중인 과거 시장 시각',
                             speed INT NOT NULL COMMENT '현재 배속',
                             status VARCHAR(20) NOT NULL COMMENT 'ACTIVE, CLOSED',
                             initial_asset DECIMAL(19,8) NOT NULL COMMENT '시작 총 자산 평가액',
                             final_asset DECIMAL(19,8) NULL COMMENT '종료 총 자산 평가액',
                             profit_rate DECIMAL(10,4) NULL COMMENT '최종 수익률',
                             created_at DATETIME(6) NOT NULL,
                             closed_at DATETIME(6) NULL,
                             deleted_at DATETIME(6) NULL,
                             CONSTRAINT pk_simulations PRIMARY KEY (id),
                             CONSTRAINT fk_simulations_user_id FOREIGN KEY (user_id) REFERENCES users (id),
                             CONSTRAINT fk_simulations_asset_id FOREIGN KEY (asset_id) REFERENCES assets (id)
);

CREATE TABLE candles (
                         id BIGINT NOT NULL AUTO_INCREMENT,
                         asset_id BIGINT NOT NULL,
                         timeframe VARCHAR(10) NOT NULL COMMENT '1m, 5m, 15m, 1h, 6h, 1d',
                         open_time DATETIME(6) NOT NULL COMMENT '캔들 시작 시각',
                         close_time DATETIME(6) NOT NULL COMMENT '캔들 종료 시각',
                         open_price DECIMAL(19,8) NOT NULL COMMENT '시가',
                         high_price DECIMAL(19,8) NOT NULL COMMENT '고가',
                         low_price DECIMAL(19,8) NOT NULL COMMENT '저가',
                         close_price DECIMAL(19,8) NOT NULL COMMENT '종가',
                         volume DECIMAL(30,8) NOT NULL COMMENT '거래량',
                         trade_amount DECIMAL(30,8) NOT NULL COMMENT '거래대금',
                         CONSTRAINT pk_candles PRIMARY KEY (id),
                         CONSTRAINT uk_candles_asset_timeframe_open_time UNIQUE (asset_id, timeframe, open_time),
                         CONSTRAINT fk_candles_asset_id FOREIGN KEY (asset_id) REFERENCES assets (id)
);

CREATE TABLE orders (
                        id BIGINT NOT NULL AUTO_INCREMENT,
                        user_id BIGINT NOT NULL,
                        asset_id BIGINT NOT NULL,
                        simulation_id BIGINT NOT NULL,
                        order_type VARCHAR(20) NOT NULL COMMENT 'MARKET, LIMIT',
                        side VARCHAR(20) NOT NULL COMMENT 'BUY, SELL',
                        quantity DECIMAL(19,8) NOT NULL COMMENT '주문 수량',
                        leverage INT NOT NULL COMMENT '레버리지 배율',
                        limit_price DECIMAL(19,8) NULL COMMENT '지정가 가격',
                        executed_price DECIMAL(19,8) NULL COMMENT '실제 체결 가격',
                        margin DECIMAL(19,8) NOT NULL COMMENT '주문에 사용된 증거금',
                        status VARCHAR(20) NOT NULL COMMENT 'PENDING, EXECUTED, CANCELLED',
                        created_at DATETIME(6) NOT NULL COMMENT '주문 생성 시각',
                        executed_at DATETIME(6) NULL COMMENT '주문 체결 시각',
                        cancelled_at DATETIME(6) NULL COMMENT '주문 취소 시각',
                        CONSTRAINT pk_orders PRIMARY KEY (id),
                        CONSTRAINT fk_orders_user_id FOREIGN KEY (user_id) REFERENCES users (id),
                        CONSTRAINT fk_orders_asset_id FOREIGN KEY (asset_id) REFERENCES assets (id),
                        CONSTRAINT fk_orders_simulation_id FOREIGN KEY (simulation_id) REFERENCES simulations (id)
);

CREATE TABLE positions (
                           id BIGINT NOT NULL AUTO_INCREMENT,
                           user_id BIGINT NOT NULL,
                           asset_id BIGINT NOT NULL,
                           simulation_id BIGINT NOT NULL,
                           side VARCHAR(20) NOT NULL COMMENT 'LONG, SHORT',
                           quantity DECIMAL(19,8) NOT NULL COMMENT '포지션 수량',
                           entry_price DECIMAL(19,8) NOT NULL COMMENT '진입 가격',
                           exit_price DECIMAL(19,8) NULL COMMENT '종료 가격',
                           leverage INT NOT NULL COMMENT '레버리지 배율',
                           margin DECIMAL(19,8) NOT NULL COMMENT '투입 증거금',
                           liquidation_price DECIMAL(19,8) NOT NULL COMMENT '강제 청산 가격',
                           realized_pnl DECIMAL(19,8) NULL COMMENT '실현 손익',
                           profit_rate DECIMAL(10,4) NULL COMMENT '포지션 수익률',
                           status VARCHAR(20) NOT NULL COMMENT 'OPEN, CLOSED, LIQUIDATED',
                           opened_at DATETIME(6) NOT NULL COMMENT '포지션 진입 시각',
                           closed_at DATETIME(6) NULL COMMENT '포지션 종료/청산 시각',
                           CONSTRAINT pk_positions PRIMARY KEY (id),
                           CONSTRAINT fk_positions_user_id FOREIGN KEY (user_id) REFERENCES users (id),
                           CONSTRAINT fk_positions_asset_id FOREIGN KEY (asset_id) REFERENCES assets (id),
                           CONSTRAINT fk_positions_simulation_id FOREIGN KEY (simulation_id) REFERENCES simulations (id)
);

CREATE TABLE simulation_stats (
                                  id BIGINT NOT NULL AUTO_INCREMENT,
                                  simulation_id BIGINT NOT NULL,
                                  trade_count INT NOT NULL COMMENT '총 거래 횟수',
                                  win_count INT NOT NULL COMMENT '수익 거래 수',
                                  lose_count INT NOT NULL COMMENT '손실 거래 수',
                                  long_count INT NOT NULL COMMENT '롱 진입 횟수',
                                  short_count INT NOT NULL COMMENT '숏 진입 횟수',
                                  liquidation_count INT NOT NULL COMMENT '강제 청산 횟수',
                                  max_leverage INT NOT NULL COMMENT '사용한 최대 레버리지',
                                  avg_leverage DECIMAL(10,4) NOT NULL COMMENT '평균 레버리지',
                                  market_return DECIMAL(10,4) NOT NULL COMMENT '해당 구간 BTC 수익률',
                                  avg_profit_rate DECIMAL(10,4) NULL COMMENT '평균 포지션 수익률',
                                  max_profit_rate DECIMAL(10,4) NULL COMMENT '최대 수익 거래 수익률',
                                  max_loss_rate DECIMAL(10,4) NULL COMMENT '최대 손실 거래 수익률',
                                  max_drawdown DECIMAL(10,4) NULL COMMENT '최대 낙폭',
                                  avg_holding_seconds BIGINT NULL COMMENT '평균 포지션 보유 시간',
                                  created_at DATETIME(6) NOT NULL,
                                  CONSTRAINT pk_simulation_stats PRIMARY KEY (id),
                                  CONSTRAINT uk_simulation_stats_simulation_id UNIQUE (simulation_id),
                                  CONSTRAINT fk_simulation_stats_simulation_id FOREIGN KEY (simulation_id) REFERENCES simulations (id)
);

CREATE TABLE ai_summaries (
                              id BIGINT NOT NULL AUTO_INCREMENT,
                              simulation_id BIGINT NOT NULL,
                              summary TEXT NOT NULL COMMENT 'AI가 생성한 플레이 리포트',
                              created_at DATETIME(6) NOT NULL,
                              CONSTRAINT pk_ai_summaries PRIMARY KEY (id),
                              CONSTRAINT uk_ai_summaries_simulation_id UNIQUE (simulation_id),
                              CONSTRAINT fk_ai_summaries_simulation_id FOREIGN KEY (simulation_id) REFERENCES simulations (id)
);
