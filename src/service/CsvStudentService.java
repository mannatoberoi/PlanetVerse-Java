
package service;

import model.Student;
import repository.StudentRepository;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

public class CsvStudentService {

    private final StudentRepository studentRepository =
            new StudentRepository();

    // Import students from CSV
    public void importStudents(String filePath) {

        int imported = 0;
        int rejected = 0;
        int skipped = 0;
        int rowNumber = 0;

        try (BufferedReader reader =
                     new BufferedReader(new FileReader(filePath))) {

            String line;

            while ((line = reader.readLine()) != null) {

                rowNumber++;

                // Skip header
                if (rowNumber == 1) {
                    continue;
                }

                // Skip empty rows
                if (line.trim().isEmpty()) {
                    skipped++;
                    continue;
                }

                String[] data = parseCsvLine(line);

                if (data.length != 5) {
                    rejected++;
                    System.out.println(
                            "Row " + rowNumber
                            + " rejected: Expected 5 columns."
                    );
                    continue;
                }

                try {

                    int id = Integer.parseInt(data[0].trim());
                    String name = data[1].trim();
                    String email = data[2].trim();
                    String department = data[3].trim();
                    double cgpa = Double.parseDouble(data[4].trim());

                    if (id <= 0) {
                        throw new IllegalArgumentException(
                                "Student ID must be positive."
                        );
                    }

                    if (name.isEmpty()) {
                        throw new IllegalArgumentException(
                                "Name cannot be empty."
                        );
                    }

                    if (department.isEmpty()) {
                        throw new IllegalArgumentException(
                                "Department cannot be empty."
                        );
                    }

                    if (!email.matches(
                            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {

                        throw new IllegalArgumentException(
                                "Invalid email format."
                        );
                    }

                    if (cgpa < 0 || cgpa > 10) {
                        throw new IllegalArgumentException(
                                "CGPA must be between 0 and 10."
                        );
                    }

                    Student student = new Student(
                            id, name, email, department, cgpa
                    );

                    if (studentRepository.save(student)) {
                        imported++;
                    } else {
                        rejected++;
                        System.out.println(
                                "Row " + rowNumber
                                + " rejected: Student could not be saved. "
                                + "Possible duplicate ID/email."
                        );
                    }

                } catch (NumberFormatException e) {

                    rejected++;
                    System.out.println(
                            "Row " + rowNumber
                            + " rejected: Invalid number format."
                    );

                } catch (IllegalArgumentException e) {

                    rejected++;
                    System.out.println(
                            "Row " + rowNumber
                            + " rejected: " + e.getMessage()
                    );
                }
            }

        } catch (IOException e) {

            System.out.println("CSV import failed: " + e.getMessage());
            return;
        }

        System.out.println("\n========== IMPORT SUMMARY ==========");
        System.out.println("Imported rows: " + imported);
        System.out.println("Rejected rows: " + rejected);
        System.out.println("Skipped rows: " + skipped);
        System.out.println("===================================");
    }

    // Export students to CSV
    public void exportStudents(String filePath) {

        List<Student> students = studentRepository.findAll();

        try (BufferedWriter writer =
                     new BufferedWriter(new FileWriter(filePath))) {

            writer.write("ID,Name,Email,Department,CGPA");
            writer.newLine();

            for (Student student : students) {

                writer.write(
                        student.getUserId() + ","
                        + escapeCsv(student.getName()) + ","
                        + escapeCsv(student.getEmail()) + ","
                        + escapeCsv(student.getDepartment()) + ","
                        + student.getCgpa()
                );

                writer.newLine();
            }

            System.out.println(
                    "Student report exported successfully to: "
                    + filePath
            );

        } catch (IOException e) {

            System.out.println("CSV export failed: " + e.getMessage());
        }
    }

    // Parse a CSV line while handling quoted fields
    private String[] parseCsvLine(String line) {

        java.util.List<String> fields = new java.util.ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean insideQuotes = false;

        for (int i = 0; i < line.length(); i++) {

            char ch = line.charAt(i);

            if (ch == '"') {

                if (insideQuotes && i + 1 < line.length()
                        && line.charAt(i + 1) == '"') {

                    field.append('"');
                    i++;

                } else {
                    insideQuotes = !insideQuotes;
                }

            } else if (ch == ',' && !insideQuotes) {

                fields.add(field.toString());
                field.setLength(0);

            } else {

                field.append(ch);
            }
        }

        fields.add(field.toString());

        return fields.toArray(new String[0]);
    }

    // Escape CSV output
    private String escapeCsv(String value) {

        if (value == null) {
            return "";
        }

        if (value.contains(",")
                || value.contains("\"")
                || value.contains("\n")) {

            return "\"" + value.replace("\"", "\"\"") + "\"";
        }

        return value;
    }
}
