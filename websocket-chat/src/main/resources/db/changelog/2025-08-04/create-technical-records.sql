INSERT INTO roles (id, name)
SELECT nextval('roles_seq'), 'ROLE_ADMIN'
WHERE NOT EXISTS (
    SELECT 1 FROM roles WHERE name = 'ROLE_ADMIN'
);

INSERT INTO roles (id, name)
SELECT nextval('roles_seq'), 'ROLE_USER'
WHERE NOT EXISTS (
    SELECT 1 FROM roles WHERE name = 'ROLE_USER'
);

INSERT INTO users (id, username, password)
SELECT nextval('users_seq'), 'admin', '$2a$10$lXYDS8RFlk3upPuA4q4I3.LIHJbWyAf3O2P0N7CfXGNkRQOE.eVQi'
WHERE NOT EXISTS(
    SELECT 1 FROM users WHERE username = 'admin'
);

INSERT INTO users_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r
WHERE u.username = 'admin' AND r.name = 'ROLE_ADMIN'
  AND NOT EXISTS(
    SELECT 1 FROM users_roles ur WHERE ur.role_id = r.id AND ur.user_id = u.id
);

