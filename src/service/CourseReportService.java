
package service;

import dao.StudentDAO;
import dao.CourseDAO;
import dao.EnrollmentDAO;
import model.Course;
import model.Student;
import model.Enrollment;

import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

public class CourseReportService {

    private final StudentDAO studentDAO = new StudentDAO();
    private final CourseDAO courseDAO = new CourseDAO();
    private final EnrollmentDAO enrollmentDAO = new EnrollmentDAO();

    public void printCourseReport(int courseId) {

        Course course = courseDAO.getCourseById(courseId);

        if (course == null) {
            System.out.println("Course not found.");
            return;
        }

        List<Student> allStudents = studentDAO.getAllStudents();

        List<Student> eligible = allStudents.stream()
                .filter(course::isEligible)
                .sorted((s1, s2) ->
                        Double.compare(s2.getCgpa(), s1.getCgpa()))
                .collect(Collectors.toList());

        System.out.println("\n===== COURSE REPORT: "
                + course.getCourseName() + " =====");

        System.out.println("Minimum CGPA: "
                + course.getMinimumCgpa());

        System.out.println("Eligible students: "
                + eligible.size());

        System.out.println("\n--- Eligible Students (sorted by CGPA) ---");

        eligible.forEach(s -> System.out.println(
                s.getName() + " | "
                + s.getDepartment() + " | CGPA: "
                + s.getCgpa()));

        System.out.println("\n--- Top 5 Candidates ---");

        eligible.stream()
                .limit(5)
                .forEach(s -> System.out.println(
                        s.getName() + " | CGPA: "
                        + s.getCgpa()));

        System.out.println("\n--- Eligible Student Names ---");

        eligible.stream()
                .map(Student::getName)
                .forEach(System.out::println);

        System.out.println("\n--- Unique Departments ---");

        eligible.stream()
                .map(Student::getDepartment)
                .distinct()
                .forEach(System.out::println);

        OptionalDouble averageCgpa = eligible.stream()
                .mapToDouble(Student::getCgpa)
                .average();

        System.out.println("\nAverage CGPA of eligible students: "
                + (averageCgpa.isPresent()
                ? averageCgpa.getAsDouble()
                : "N/A"));

        List<Enrollment> enrollments =
                enrollmentDAO.getAllEnrollments();

        Map<String, Long> statusCounts = enrollments.stream()
                .filter(e -> e.getCourse().getCourseId() == courseId)
                .collect(Collectors.groupingBy(
                        e -> e.getStatus().name(),
                        Collectors.counting()));

        System.out.println("\n--- Enrollment Status Counts ---");

        if (statusCounts.isEmpty()) {
            System.out.println("No enrollment records found.");
        } else {
            statusCounts.forEach((status, count) ->
                    System.out.println(status + ": " + count));
        }
    }
}
