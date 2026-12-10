# Caching Strategy — ExamWizards (`CacheConfig.java` & `CourseCatalogService.java`)

## 1. Why Redis Was Selected
ExamWizards serves public catalog and platform statistics to all unauthenticated visitors on the landing page. Without caching, every page load triggers multiple MySQL `COUNT(*)` and join queries. **Redis** (`redis:7-alpine`) was chosen over local in-memory caching (e.g., Caffeine) because:
- It is shared across horizontally scaled backend replicas (`deployment.yaml` `replicas: 2`).
- It supports native per-key TTL expiration.
- It decouples read-heavy catalog traffic from transactional MySQL connections.

## 2. What Data Is Cached & TTL Strategy
| Cache Name | Key | Method | TTL | Justification |
|---|---|---|---|---|
| `publicCourses` | `'all'` | `CourseCatalogService.getPublicCoursesWithStats()` | **10 minutes** | Public catalog changes infrequently; high read-to-write ratio. |
| `publicStats` | `'summary'` | `StatisticsService.getPublicStatistics()` | **2 minutes** | Landing-page counters tolerate slight staleness while avoiding repeated `COUNT(*)` scans. |

*(Private courses, exam questions, and user-specific results are **not** cached to avoid authorization leaks.)*

## 3. Cache-Aside Pattern & Invalidation
- **Read Path (`@Cacheable`)**: Spring checks Redis first. On a cache miss, it queries MySQL, serializes the response via `GenericJackson2JsonRedisSerializer`, and stores it in Redis with the configured TTL.
- **Write/Invalidation Path (`@CacheEvict`)**: When an instructor creates, updates, or deletes a course in `CourseController`, `courseCatalogService.evictPublicCatalogCache()` evicts both `publicCourses` and `publicStats` (`allEntries = true`).
- **Consistency Trade-off**: Between TTL refreshes (max 2m for stats, 10m for enrollment counts), counts may be eventually consistent; explicit eviction on course CRUD keeps catalog structure immediately consistent.

## 4. Redis Failure Handling (Graceful Degradation)
`CacheConfig` registers a custom `CacheErrorHandler` overriding `handleCacheGetError`, `handleCachePutError`, `handleCacheEvictError`, and `handleCacheClearError`. If Redis is stopped or unreachable:
1. A warning is logged (`Redis GET failed for cache ...; falling back to DB`).
2. The exception is swallowed so the request transparently falls back to MySQL.
3. `application.properties` keeps `management.health.redis.enabled=false` by default in dev/test so temporary cache outages do not crash the API.

## 5. Live Demonstration Procedure
1. Start stack: `docker compose up -d`
2. Hit `GET http://localhost:8080/api/courses/public` twice:
   - First call logs `Cache miss for publicCourses; querying MySQL`.
   - Second call returns from Redis without hitting MySQL (`docker exec examport-redis redis-cli KEYS "*"` shows `publicCourses::all`).
3. Stop Redis (`docker stop examport-redis`) and call `GET http://localhost:8080/api/courses/public` again -> API still returns `200 OK` from MySQL while logging the graceful fallback warning.
4. Restart Redis (`docker start examport-redis`).
