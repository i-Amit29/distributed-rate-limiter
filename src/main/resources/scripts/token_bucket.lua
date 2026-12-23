-- 1. Read configuration supplied by the application
local capacity = tonumber(ARGV[1])
local refill_rate = tonumber(ARGV[2])
local requested_tokens = tonumber(ARGV[3]) or 1

-- 2. Get the current time from Redis
local time = redis.call('TIME')

local now_ms =
    tonumber(time[1]) * 1000 +
    math.floor(tonumber(time[2]) / 1000)

-- 3. Read the bucket state from Redis
local bucket_key = KEYS[1]

local tokens = tonumber(
    redis.call('HGET', bucket_key, 'tokens')
)

local last_refill_ms = tonumber(
    redis.call('HGET', bucket_key, 'last_refill_ms')
)

-- 4. Initialize a new bucket if it does not exist
if tokens == nil or last_refill_ms == nil then
    tokens = capacity
    last_refill_ms = now_ms
end

-- 5. Calculate elapsed time
local elapsed_ms = math.max(0, now_ms - last_refill_ms)

local elapsed_seconds = elapsed_ms / 1000

-- 6. Calculate newly generated tokens
local new_tokens = elapsed_seconds * refill_rate

tokens = math.min(capacity, tokens + new_tokens)

-- 7. Update the refill timestamp
last_refill_ms = now_ms

-- 8. Check whether the request is allowed
local allowed = 0

if tokens >= requested_tokens then
    tokens = tokens - requested_tokens
    allowed = 1
end

-- Calculate the remaining whole tokens.
local remaining_tokens = math.floor(tokens)

-- Calculate retry time if the request was rejected.
local retry_after_seconds = 0

if allowed == 0 then
    local tokens_needed = requested_tokens - tokens
    retry_after_seconds = math.ceil(tokens_needed / refill_rate)
end

-- Save the updated bucket state.
redis.call('HSET', bucket_key,
    'tokens', tokens,
    'last_refill_ms', last_refill_ms
)

-- Expire the bucket after its full refill duration.
local ttl_ms = math.ceil((capacity / refill_rate) * 1000)
redis.call('PEXPIRE', bucket_key, ttl_ms)

-- Return all three values to Java.
return {allowed, remaining_tokens, retry_after_seconds}