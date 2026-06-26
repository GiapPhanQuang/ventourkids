-- V11: Add role column to accounts table
-- This migration adds a denormalized role column for quick role lookup.
-- The canonical RBAC system remains in the account_roles table.

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS role VARCHAR(64) NOT NULL DEFAULT 'PARENT';

ALTER TABLE accounts
    DROP CONSTRAINT IF EXISTS ck_accounts_role;

ALTER TABLE accounts
    ADD CONSTRAINT ck_accounts_role
    CHECK (role IN (
        'ADMIN',
        'PARENT',
        'TEACHER',
        'TOUR_GUIDE',
        'TOUR_MANAGER',
        'TOUR_OPERATOR_STAFF',
        'SCHOOL_REPRESENTATIVE',
        'SALES_STAFF'
    ));
