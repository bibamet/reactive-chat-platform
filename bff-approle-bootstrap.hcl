# Читать role-id (опционально, но удобно)
path "auth/approle/role/bff-role/role-id" {
  capabilities = ["read"]
}

# Создавать secret-id для роли
path "auth/approle/role/bff-role/secret-id" {
  capabilities = ["update"]
}