package com.smartstreet;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ApiController implements WebMvcConfigurer {
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder encoder;
    private final Path uploadRoot;
    private final SecureRandom random = new SecureRandom();

    public ApiController(JdbcTemplate jdbc, BCryptPasswordEncoder encoder,
                         @Value("${app.upload-dir:uploads}") String uploadDir) throws IOException {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(uploadRoot);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
            .addResourceLocations(uploadRoot.toUri().toString());
    }

    @GetMapping("/captcha")
    public Map<String, String> captcha(HttpSession session) {
        String code = randomCode();
        session.setAttribute("captcha", code);
        return Map.of("captcha", code);
    }

    private String randomCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 5; i++) s.append(chars.charAt(random.nextInt(chars.length())));
        return s.toString();
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, String> body) {
        String name = required(body, "fullName");
        String phone = required(body, "phone");
        String email = required(body, "email").toLowerCase(Locale.ROOT);
        String password = required(body, "password");
        if (!phone.matches("[0-9]{10,15}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid phone number.");
        if (password.length() < 8)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least 8 characters.");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email=?", Integer.class, email);
        if (exists != null && exists > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered.");
        jdbc.update("INSERT INTO users(full_name,phone,email,password_hash) VALUES(?,?,?,?)",
            name, phone, email, encoder.encode(password));
        return Map.of("message", "Registration successful. Please log in.");
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body, HttpSession session) {
        verifyCaptcha(body, session);
        String email = required(body, "email").toLowerCase(Locale.ROOT);
        String password = required(body, "password");
        String role = body.getOrDefault("role", "USER").toUpperCase(Locale.ROOT);
        if ("ADMIN".equals(role)) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id,full_name,email,password_hash FROM admins WHERE email=?", email);
            if (rows.isEmpty() || !encoder.matches(password, String.valueOf(rows.get(0).get("password_hash"))))
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid admin login.");
            Map<String,Object> admin = rows.get(0);
            session.setAttribute("role", "ADMIN");
            session.setAttribute("accountId", ((Number)admin.get("id")).longValue());
            session.setAttribute("name", admin.get("full_name"));
            return Map.of("role", "ADMIN", "name", admin.get("full_name"));
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT id,full_name,email,password_hash FROM users WHERE email=?", email);
        if (rows.isEmpty() || !encoder.matches(password, String.valueOf(rows.get(0).get("password_hash"))))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid user login.");
        Map<String,Object> user = rows.get(0);
        session.setAttribute("role", "USER");
        session.setAttribute("accountId", ((Number)user.get("id")).longValue());
        session.setAttribute("name", user.get("full_name"));
        return Map.of("role", "USER", "name", user.get("full_name"));
    }

    private void verifyCaptcha(Map<String,String> body, HttpSession session) {
        String expected = (String) session.getAttribute("captcha");
        session.removeAttribute("captcha");
        if (expected == null || !expected.equalsIgnoreCase(body.getOrDefault("captcha", "")))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CAPTCHA is incorrect or expired. Refresh it.");
    }

    @PostMapping("/logout")
    public Map<String,String> logout(HttpSession session) {
        session.invalidate();
        return Map.of("message", "Logged out.");
    }

    @GetMapping("/me")
    public Map<String,Object> me(HttpSession session) {
        requireLogin(session);
        return Map.of("role", session.getAttribute("role"),
            "name", session.getAttribute("name"),
            "accountId", session.getAttribute("accountId"));
    }

    @PostMapping(value="/complaints", consumes="multipart/form-data")
    public Map<String,Object> createComplaint(
            @RequestParam String category,
            @RequestParam String description,
            @RequestParam String locationText,
            @RequestParam(required=false) String latitude,
            @RequestParam(required=false) String longitude,
            @RequestParam MultipartFile problemPhoto,
            HttpSession session) throws IOException {
        requireRole(session, "USER");
        if (problemPhoto.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please upload a problem photo.");
        String photo = savePhoto(problemPhoto);
        Long userId = accountId(session);
        jdbc.update("INSERT INTO complaints(user_id,category,description,location_text,latitude,longitude,problem_photo_path,status) VALUES(?,?,?,?,?,?,?,'PENDING')",
            userId, category, description, locationText,
            parseDouble(latitude), parseDouble(longitude), photo);
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return Map.of("message", "Complaint submitted.", "complaintId", id);
    }

    @GetMapping("/complaints/mine")
    public List<Map<String,Object>> myComplaints(HttpSession session) {
        requireRole(session, "USER");
        return jdbc.queryForList("SELECT c.*,u.full_name,u.phone FROM complaints c JOIN users u ON u.id=c.user_id WHERE c.user_id=? ORDER BY c.created_at DESC", accountId(session));
    }

    @GetMapping("/admin/complaints")
    public List<Map<String,Object>> allComplaints(HttpSession session) {
        requireRole(session, "ADMIN");
        return jdbc.queryForList("SELECT c.*,u.full_name,u.phone,u.email FROM complaints c JOIN users u ON u.id=c.user_id ORDER BY c.created_at DESC");
    }

    @PostMapping(value="/admin/complaints/{id}/update", consumes="multipart/form-data")
    public Map<String,String> updateComplaint(@PathVariable long id,
            @RequestParam String status,
            @RequestParam(required=false) String note,
            @RequestParam(required=false) MultipartFile resolutionPhoto,
            HttpSession session) throws IOException {
        requireRole(session, "ADMIN");
        String normalized = status.toUpperCase(Locale.ROOT);
        if (!Set.of("PENDING","IN_PROGRESS","RESOLVED").contains(normalized))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid complaint status.");
        String photoPath = null;
        if (resolutionPhoto != null && !resolutionPhoto.isEmpty()) photoPath = savePhoto(resolutionPhoto);
        if ("RESOLVED".equals(normalized) && photoPath == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a resolution photo before resolving.");
        jdbc.update("UPDATE complaints SET status=?,resolution_description=?,resolution_photo_path=COALESCE(?,resolution_photo_path) WHERE id=?",
            normalized, note, photoPath, id);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM complaints WHERE id=?", Integer.class, id);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Complaint not found.");
        jdbc.update("INSERT INTO complaint_updates(complaint_id,admin_id,status,note,resolution_photo_path) VALUES(?,?,?,?,?)",
            id, accountId(session), normalized, note, photoPath);
        return Map.of("message", "Complaint updated.");
    }

    @GetMapping("/complaints/{id}/history")
    public List<Map<String,Object>> history(@PathVariable long id, HttpSession session) {
        requireLogin(session);
        if ("USER".equals(session.getAttribute("role"))) {
            Integer owns = jdbc.queryForObject("SELECT COUNT(*) FROM complaints WHERE id=? AND user_id=?",
                Integer.class, id, accountId(session));
            if (owns == null || owns == 0) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        } else requireRole(session, "ADMIN");
        return jdbc.queryForList("SELECT * FROM complaint_updates WHERE complaint_id=? ORDER BY created_at", id);
    }

    private String savePhoto(MultipartFile file) throws IOException {
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only image files are allowed.");
        if (file.getSize() > 8 * 1024 * 1024)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image must be 8 MB or smaller.");
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        String name = UUID.randomUUID() + (ext == null ? ".img" : "." + ext.replaceAll("[^A-Za-z0-9]", ""));
        Path target = uploadRoot.resolve(name).normalize();
        if (!target.startsWith(uploadRoot)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        return "/uploads/" + name;
    }

    private String required(Map<String,String> body, String key) {
        String v = body.get(key);
        if (v == null || v.trim().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " is required.");
        return v.trim();
    }
    private Double parseDouble(String s) {
        try { return s == null || s.isBlank() ? null : Double.parseDouble(s); }
        catch (NumberFormatException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid GPS coordinates."); }
    }
    private void requireLogin(HttpSession s) {
        if (s.getAttribute("accountId") == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in.");
    }
    private void requireRole(HttpSession s, String role) {
        requireLogin(s);
        if (!role.equals(s.getAttribute("role"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied.");
    }
    private Long accountId(HttpSession s) { return ((Number)s.getAttribute("accountId")).longValue(); }
}
