UPDATE menu_badges
SET badge = 'BEST'
WHERE badge = 'BEST_SELLER';

ALTER TABLE menu_badges
DROP CONSTRAINT IF EXISTS menu_badges_badge_check;

ALTER TABLE menu_badges
ADD CONSTRAINT menu_badges_badge_check
CHECK (badge IN ('BEST', 'NEW', 'POPULAR'));
