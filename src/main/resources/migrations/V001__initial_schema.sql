-- Savs Core Initial Migration
-- V001__initial_schema.sql

CREATE TABLE IF NOT EXISTS savs_metadata (
    `key` VARCHAR(64) PRIMARY KEY,
    `value` TEXT NOT NULL
);
