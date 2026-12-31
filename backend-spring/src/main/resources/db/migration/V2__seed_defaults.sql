-- PROJECT 087: Default System Config (Flyway V2)

INSERT INTO system_config (config_key, config_value, updated_by)
VALUES
    ('decision_thresholds', '{"flagMin": 35, "holdMin": 75}'::jsonb, 'system'),
    ('rule_limits', '{"nightAmountMax": 15000, "velocity1hMax": 5, "avgMultiplier": 5.0, "avgMinAmount": 5000, "upiDrainRatio": 0.85, "smallTxn10mMax": 3, "smallTxnAmountMax": 100, "locationMismatchMinAmount": 3000, "riskyCategoryMinAmount": 5000}'::jsonb, 'system'),
    ('scoring_weights', '{"ruleWeight": 0.40, "mlWeight": 0.60}'::jsonb, 'system')
ON CONFLICT (config_key) DO NOTHING;
