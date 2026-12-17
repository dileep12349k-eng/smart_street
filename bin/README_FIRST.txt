SMART STREET LIGHT FAULT REPORT SYSTEM - UPDATED STARTER

Technology:
- Java 17
- Spring Boot 3
- Maven
- MySQL 8
- HTML, CSS, JavaScript

IMPORTANT:
This is a runnable starter implementation, not a production deployment.
It includes registration/login with server-generated CAPTCHA, exactly two seeded admin accounts,
manual or GPS complaint location, user complaint photo upload, admin resolution photo upload,
complaint status history, and MySQL persistence.

SETUP:
1. Install Java 17, MySQL Server 8, and Maven.
2. Create a MySQL database:
   CREATE DATABASE smart_street_db;
3. Open src/main/resources/application.properties.
4. Set spring.datasource.username and spring.datasource.password to your MySQL credentials.
5. Open a terminal in this project folder and run:
   mvn spring-boot:run
6. Open http://localhost:8080

DEFAULT ADMIN ACCOUNTS:
Admin 1: admin1@smartstreet.local
Password: ChangeMe_Admin1!
Admin 2: admin2@smartstreet.local
Password: ChangeMe_Admin2!

Change these passwords before using the app beyond local testing. The two accounts are seeded by
the backend and there is no public admin registration page. Only those two admin emails are
created as administrators by this starter.

PHOTO STORAGE:
Uploaded images are stored in the ./uploads folder. MySQL stores the image paths.
Back up BOTH the MySQL database and the uploads folder. MySQL alone does not contain the image
bytes in this design.

DATA RETENTION:
Complaint records and status history are not deleted when a complaint is resolved or when a user
logs out. They remain in MySQL unless someone manually deletes database records. Regular backups
are still required to protect against disk failure or accidental deletion.

LOCATION:
Users can type an address or use browser GPS. GPS requires permission and usually works on
localhost or HTTPS. Users should verify the location before submitting.

SECURITY NOTES:
- CAPTCHA is generated and checked on the server and stored in the user's HTTP session.
- Passwords are stored as BCrypt hashes.
- Admin authorization is checked by the backend.
- This starter uses HTTP sessions. For public deployment, add HTTPS, CSRF protection,
  login rate limits, stronger session controls, secure secret management, and an admin password
  change flow. Do not expose it directly to the public internet as-is.
