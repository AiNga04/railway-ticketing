package dev.jamie.ddd.infrastructure.distributed.redisson.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
public class RedissonConfig {

    @Value("${spring.data.redis.host:127.0.0.1}")
    private String redisHost;

    @Value("${spring.data.redis.port:6319}")
    private int redisPort;

    @Value("${spring.data.redis.password:}")
    private String redisPassword;

    @Value("${spring.data.redis.database:0}")
    private int redisDatabase;

    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient() {
        Config config = new Config();
        String address = String.format("redis://%s:%d", redisHost, redisPort);

        var singleServerConfig = config.useSingleServer()
                .setAddress(address)
                .setDatabase(redisDatabase)
                .setConnectionPoolSize(50)          // Tối đa 50 kết nối đồng thời
                .setConnectionMinimumIdleSize(10)   // Duy trì sẵn 10 kết nối ấm
                .setConnectTimeout(3000)            // Timeout kết nối 3s
                .setTimeout(3000)                   // Timeout chờ phản hồi lệnh Redis 3s
                .setRetryAttempts(3)                // Thử lại 3 lần nếu rớt gói tin tạm thời
                .setRetryInterval(500);

        if (StringUtils.hasLength(redisPassword)) {
            singleServerConfig.setPassword(redisPassword);
        }

        return Redisson.create(config);
    }
}