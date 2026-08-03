-- Structured media attachments for blog posts.
-- Each item may contain: url/fileUrl, mediaType, caption, students, faceMatches.

ALTER TABLE IF EXISTS public.blog_posts
    ADD COLUMN IF NOT EXISTS media jsonb NOT NULL DEFAULT '[]'::jsonb;

UPDATE public.blog_posts
SET media = '[]'::jsonb
WHERE media IS NULL;

DO $$
BEGIN
    IF to_regclass('public.blog_posts') IS NOT NULL
       AND NOT EXISTS (
           SELECT 1
           FROM pg_constraint
           WHERE conrelid = 'public.blog_posts'::regclass
             AND conname = 'blog_posts_media_is_array'
       ) THEN
        ALTER TABLE public.blog_posts
            ADD CONSTRAINT blog_posts_media_is_array
            CHECK (jsonb_typeof(media) = 'array');
    END IF;
END $$;

COMMENT ON COLUMN public.blog_posts.media IS
    'Structured image/video attachments with optional tagged students and face matches.';
