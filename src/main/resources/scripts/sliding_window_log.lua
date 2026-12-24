-- 1. Read configuration from Java
local max_requests = tonumber(ARGV[1])
local window_ms = tonumber(ARGV[2])
local request_id = ARGV[3]

-- 2. Get current time from Redis
local time = redis.call('TIME')

local now_ms =
    tonumber(time[1]) * 1000 +
    math.floor(tonumber(time[2]) / 1000)

-- 3. Identify the Redis Sorted Set
local bucket_key = KEYS[1]

-- 4. Calculate the beginning of the sliding window
local window_start = now_ms - window_ms

-- 5. Remove expired requests
redis.call(
    'ZREMRANGEBYSCORE',
    bucket_key,
    '-inf',
    window_start
)

-- 6. Count requests remaining in the window
local request_count = redis.call('ZCARD', bucket_key)

-- 7. Check whether the new request is allowed
local allowed = 0
local remaining_requests = 0
local retry_after_seconds = 0

if request_count < max_requests then

    -- Record the new request using its timestamp
    -- as the score and UUID as its unique member.
    redis.call(
        'ZADD',
        bucket_key,
        now_ms,
        request_id
    )

    allowed = 1
    remaining_requests = max_requests - request_count - 1

    -- Keep the Sorted Set only as long as needed.
    redis.call('PEXPIRE', bucket_key, window_ms)

else

    -- Find the oldest request in the window.
    local oldest_request = redis.call(
        'ZRANGE',
        bucket_key,
        0,
        0,
        'WITHSCORES'
    )

    local oldest_timestamp = tonumber(oldest_request[2])

    -- Calculate when the oldest request expires.
    local wait_ms = oldest_timestamp + window_ms - now_ms

    retry_after_seconds = math.ceil(wait_ms / 1000)
end

-- 8. Return the decision to Java
return {
    allowed,
    remaining_requests,
    retry_after_seconds
}