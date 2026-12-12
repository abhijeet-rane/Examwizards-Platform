package com.ExamPort.ExamPort.Service;

import com.ExamPort.ExamPort.Entity.Course;
import com.ExamPort.ExamPort.Entity.CourseVisibility;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Repository.CourseRepository;
import com.ExamPort.ExamPort.Repository.EnrollmentRepository;
import com.ExamPort.ExamPort.Repository.Exam_repo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cache-aside service for the public course catalog and explicit cache invalidation.
 */
@Service
public class CourseCatalogService {

    private static final Logger logger = LoggerFactory.getLogger(CourseCatalogService.class);

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired(required = false)
    private Exam_repo examRepository;

    @Cacheable(value = "publicCourses", key = "'all'")
    public List<Map<String, Object>> getPublicCoursesWithStats() {
        logger.info("Cache miss for publicCourses; querying MySQL");
        List<Course> publicCourses = courseRepository.findByVisibility(CourseVisibility.PUBLIC);
        List<Map<String, Object>> coursesWithStats = new ArrayList<>();

        Map<Long, Long> enrollmentCountsByCourse = new HashMap<>();
        Map<Long, Integer> examCountsByCourse = new HashMap<>();
        if (!publicCourses.isEmpty()) {
            List<Long> courseIds = new ArrayList<>(publicCourses.size());
            for (Course course : publicCourses) {
                if (course.getId() != null) {
                    courseIds.add(course.getId());
                }
            }
            if (!courseIds.isEmpty()) {
                for (Object[] row : enrollmentRepository.countEnrolledGroupedByCourseIds(courseIds)) {
                    if (row[0] != null && row[1] != null) {
                        enrollmentCountsByCourse.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
                    }
                }
                if (examRepository != null) {
                    try {
                        for (Object[] row : examRepository.countGroupedByCourseIds(courseIds)) {
                            if (row[0] != null && row[1] != null) {
                                examCountsByCourse.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
                            }
                        }
                    } catch (Exception ex) {
                        logger.debug("Batch exam count skipped in publicCourses: {}", ex.getMessage());
                    }
                }
            }
        }

        for (Course course : publicCourses) {
            Map<String, Object> courseData = new HashMap<>();
            courseData.put("id", course.getId());
            courseData.put("name", course.getName());
            courseData.put("description", course.getDescription());
            courseData.put("visibility", course.getVisibility() != null ? course.getVisibility().name() : null);
            courseData.put("pricing", course.getPricing() != null ? course.getPricing().name() : null);
            courseData.put("price", course.getPrice());

            User cInstructor = course.getInstructor();
            if (cInstructor != null) {
                Map<String, Object> instructorData = new HashMap<>();
                instructorData.put("id", cInstructor.getId());
                instructorData.put("username", cInstructor.getUsername());
                instructorData.put("fullName", cInstructor.getFullName() != null
                        ? cInstructor.getFullName() : cInstructor.getUsername());
                courseData.put("instructor", instructorData);
            } else {
                Map<String, Object> fallback = new HashMap<>();
                fallback.put("id", 0L);
                fallback.put("username", "unknown");
                fallback.put("fullName", "Unknown Instructor");
                courseData.put("instructor", fallback);
            }

            Long enc = enrollmentCountsByCourse.getOrDefault(course.getId(), 0L);
            courseData.put("enrollmentCount", enc);
            courseData.put("examCount", examCountsByCourse.getOrDefault(course.getId(), 0));

            coursesWithStats.add(courseData);
        }
        return coursesWithStats;
    }

    @Caching(evict = {
            @CacheEvict(value = "publicCourses", allEntries = true),
            @CacheEvict(value = "publicStats", allEntries = true)
    })
    public void evictPublicCatalogCache() {
        logger.info("Evicted publicCourses and publicStats caches after catalog mutation");
    }
}
