CREATE TABLE IF NOT EXISTS blog_posts (
    id UUID PRIMARY KEY,
    slug VARCHAR(180) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    excerpt VARCHAR(500) NOT NULL,
    content TEXT NOT NULL,
    cover_image_url VARCHAR(1000),
    author_id UUID NOT NULL REFERENCES accounts(id),
    author_name VARCHAR(120) NOT NULL,
    category VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    published_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_blog_post_category
        CHECK (category IN ('NEWS', 'ANNOUNCEMENT', 'POLICY_UPDATE', 'TOUR_STORY')),
    CONSTRAINT chk_blog_post_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT chk_blog_post_published_at
        CHECK (status <> 'PUBLISHED' OR published_at IS NOT NULL)
);

CREATE INDEX IF NOT EXISTS idx_blog_posts_public
    ON blog_posts (status, published_at DESC);
CREATE INDEX IF NOT EXISTS idx_blog_posts_category
    ON blog_posts (category, status, published_at DESC);

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES (
    '10000000-0000-4000-8000-0000000000B1',
    'BLOG_MANAGE',
    'Manage blog',
    'Create, edit, publish and archive VentourKids blog posts',
    NOW(),
    NOW()
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM roles r
JOIN permissions p ON p.code = 'BLOG_MANAGE'
WHERE r.code = 'ADMIN'
ON CONFLICT (role_id, permission_id) DO NOTHING;
