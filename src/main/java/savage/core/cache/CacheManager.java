package savage.core.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import savage.core.SavsCore;

public class CacheManager {

    /**
     * Registers a typed Caffeine cache with short TTL and bounded size.
     * @param name The name of the cache for logging.
     * @param spec The caffeine spec or defaults.
     * @return A managed Caffeine cache.
     */
    public <K, V> Cache<K, V> registerCache(String name, String spec) {
        SavsCore.LOGGER.info("Registering cache: {}", name);
        // spec example: "maximumSize=10000,expireAfterWrite=1m"
        return Caffeine.from(spec).build();
    }

    public <K, V> Cache<K, V> createDefaultCache(String name) {
        return registerCache(name, "maximumSize=500,expireAfterWrite=30s");
    }
}
