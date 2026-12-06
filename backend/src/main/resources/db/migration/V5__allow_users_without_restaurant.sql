ALTER TABLE users DROP CONSTRAINT chk_users_admin_assignment;

ALTER TABLE users ADD CONSTRAINT chk_users_admin_assignment CHECK (
    (is_platform_admin AND restaurant_id IS NULL AND role_id IS NULL)
    OR
    (NOT is_platform_admin AND (
        (restaurant_id IS NULL AND role_id IS NULL)
        OR
        (restaurant_id IS NOT NULL AND role_id IS NOT NULL)
    ))
);