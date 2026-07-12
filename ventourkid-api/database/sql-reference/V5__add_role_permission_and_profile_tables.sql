CREATE TABLE roles (
    id UUID PRIMARY KEY,
    code VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    is_system_role BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE permissions (
    id UUID PRIMARY KEY,
    code VARCHAR(120) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE account_roles (
    account_id UUID NOT NULL,
    role_id UUID NOT NULL,
    assigned_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (account_id, role_id),
    CONSTRAINT fk_account_roles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE,
    CONSTRAINT fk_account_roles_role
        FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
);

CREATE TABLE role_permissions (
    role_id UUID NOT NULL,
    permission_id UUID NOT NULL,
    granted_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_role_permissions_role
        FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE,
    CONSTRAINT fk_role_permissions_permission
        FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE
);

CREATE TABLE parent_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_parent_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE teacher_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_teacher_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE admin_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_admin_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE school_representative_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_school_representative_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE sales_staff_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_sales_staff_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE tour_manager_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_tour_manager_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE tour_operator_staff_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_tour_operator_staff_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE tour_guide_profiles (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_tour_guide_profiles_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

INSERT INTO roles (id, code, name, description, is_system_role, created_at, updated_at)
VALUES
    ('3cabd595-6bb5-4e42-8efb-5222d00ee3c4', 'PARENT', 'Parent', 'Parent account role', TRUE, NOW(), NOW()),
    ('a8b5b33b-55da-44f7-b11b-173667434869', 'ADMIN', 'Admin', 'System administrator role', TRUE, NOW(), NOW()),
    ('2c36e2f7-467d-445b-838c-5361f771e4cf', 'SCHOOL_REPRESENTATIVE', 'School Representative', 'School representative role', TRUE, NOW(), NOW()),
    ('b745a0cb-0cc2-48de-8106-0cc6f2b30513', 'SALES_STAFF', 'Sales Staff', 'Sales staff role', TRUE, NOW(), NOW()),
    ('4169e714-cddd-4b10-9e71-da732fc8f261', 'TOUR_MANAGER', 'Tour Manager', 'Tour manager role', TRUE, NOW(), NOW()),
    ('7c413715-7e44-4707-ae44-4fb7fcdcb96a', 'TOUR_OPERATOR_STAFF', 'Tour Operator Staff', 'Tour operator staff role', TRUE, NOW(), NOW()),
    ('39c9a8fb-2f30-4526-b0cc-f544c6d49b26', 'TEACHER', 'Teacher', 'Teacher role', TRUE, NOW(), NOW()),
    ('7961db58-631b-41f8-b530-225ca25efd53', 'TOUR_GUIDE', 'Tour Guide', 'Tour guide role', TRUE, NOW(), NOW());

INSERT INTO account_roles (account_id, role_id, assigned_at)
SELECT
    a.id,
    r.id,
    COALESCE(a.updated_at, a.created_at, NOW())
FROM accounts a
JOIN roles r ON r.code = a.role
ON CONFLICT (account_id, role_id) DO NOTHING;

INSERT INTO parent_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'PARENT'
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO teacher_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'TEACHER'
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO school_representative_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'SCHOOL_REPRESENTATIVE'
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO admin_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'ADMIN'
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO sales_staff_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'SALES_STAFF'
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO tour_manager_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'TOUR_MANAGER'
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO tour_operator_staff_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'TOUR_OPERATOR_STAFF'
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO tour_guide_profiles (id, account_id, created_at, updated_at)
SELECT
    a.id,
    a.id,
    a.created_at,
    a.updated_at
FROM accounts a
WHERE a.role = 'TOUR_GUIDE'
ON CONFLICT (account_id) DO NOTHING;
