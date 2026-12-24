# Читать role-id (опционально, но удобно)
path "auth/approle/role/ws-chat-role/role-id" {
  capabilities = ["read"]
}

# Создавать secret-id для роли
path "auth/approle/role/ws-chat-role/secret-id" {
  capabilities = ["update"]
}