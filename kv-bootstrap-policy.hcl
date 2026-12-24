
# Read mounted secrets engines.
path "sys/mounts" {
  capabilities = ["read"]
}

# Enable the KV secrets engine at kv/.
path "sys/mounts/kv" {
  capabilities = ["create", "update", "sudo"]
}

# Read and create the BFF database secret.
path "kv/data/bff/db" {
  capabilities = ["create", "read"]
}

# Read BFF database secret metadata.
path "kv/metadata/bff/db" {
  capabilities = ["read"]
}

# Read and create the WS Chat database secret.
path "kv/data/ws-chat/db" {
  capabilities = ["create", "read"]
}

# Read WS Chat database secret metadata.
path "kv/metadata/ws-chat/db" {
  capabilities = ["read"]
}

# Read and create the WS Chat S3 secret.
path "kv/data/ws-chat/s3" {
  capabilities = ["create", "read"]
}

# Read WS Chat S3 secret metadata.
path "kv/metadata/ws-chat/s3" {
  capabilities = ["read"]
}