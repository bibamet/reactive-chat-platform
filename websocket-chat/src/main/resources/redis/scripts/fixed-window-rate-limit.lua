local key = KEYS[1]
local limit = tonumber(ARGV[1])
local ttl = tonumber(ARGV[2])

local current = redis.call('GET', key)

if current == false then
    redis.call('SET', key, '1', 'PX', ttl)
    return { 1, 1, ttl }
end

current = redis.call('INCR', key)
local remaining_ttl = redis.call('PTTL', key)

if remaining_ttl < 0 then
    redis.call('PEXPIRE', key, ttl)
    remaining_ttl = ttl
end

if current > limit then
    return { 0, current, remaining_ttl }
else
    return { 1, current, remaining_ttl }
end



-- local current = redis.call('INCR', key)
--
-- if current == 1 then
--     redis.call('PEXPIRE', key, ttl)
-- end
--
-- local remaining-ttl = redis.call('PTTL', key)
--
-- if current > limit then
--     return { 0, current, remaining-ttl }
-- else
--     return { 1, current, remaining-ttl }
-- end
