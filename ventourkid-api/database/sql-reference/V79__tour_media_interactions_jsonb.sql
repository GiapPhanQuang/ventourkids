-- Store media likes and comments as a compact JSONB interaction log on each tour media item.
ALTER TABLE public.tour_media
    ADD COLUMN IF NOT EXISTS interactions jsonb NOT NULL DEFAULT jsonb_build_object(
        'likes', '[]'::jsonb,
        'comments', '[]'::jsonb
    );

UPDATE public.tour_media
SET interactions = jsonb_build_object(
    'likes', COALESCE(interactions->'likes', '[]'::jsonb),
    'comments', COALESCE(interactions->'comments', '[]'::jsonb)
)
WHERE interactions IS NULL
   OR jsonb_typeof(interactions) <> 'object'
   OR jsonb_typeof(COALESCE(interactions->'likes', '[]'::jsonb)) <> 'array'
   OR jsonb_typeof(COALESCE(interactions->'comments', '[]'::jsonb)) <> 'array';

CREATE INDEX IF NOT EXISTS idx_tour_media_interactions_gin
    ON public.tour_media USING gin (interactions);

COMMENT ON COLUMN public.tour_media.interactions IS
    'JSONB object for media interactions: likes [{accountId, likedAt}], comments [{id, accountId, content, createdAt}].';
