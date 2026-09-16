-- KEYS[1] = 目标 key（conversationKey）
-- ARGV... = 所有消息的 JSON 字符串

redis.call('DEL', KEYS[1])
for i = 1, #ARGV do
    redis.call('RPUSH', KEYS[1], ARGV[i])
end
return #ARGV
