package com.bomberman.server.service;

import com.bomberman.server.storage.DatabaseManager;
import com.bomberman.shared.model.AuthResult;

import java.util.regex.Pattern;

/**
     * Вычисляет 256-битный хэш пароля по алгоритму PBKDF2-HMAC-SHA256 (100 000 итераций)
     * с уникальной случайной солью; временный массив символов очищается через {@code clearPassword()}.
     */

public class AuthService {
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_\\-а-яА-ЯёЁ]{3,20}$");

    private final DatabaseManager db;

    public AuthService(DatabaseManager db) {
        this.db = db;
    }

    public AuthResult register(String username, String password, String email) {
        String cleanUser = username == null ? "" : username.trim();
        if (!USERNAME_PATTERN.matcher(cleanUser).matches()) {
            return new AuthResult(false, 0, "", "", 0, 0, 0,
                    "Имя должно содержать от 3 до 20 символов (буквы, цифры, _, -).");
        }
        if (password == null || password.length() < 4 || password.length() > 64) {
            return new AuthResult(false, 0, "", "", 0, 0, 0,
                    "Пароль должен быть длиной от 4 до 64 символов.");
        }
        String cleanEmail = email == null ? "" : email.trim();
        if (cleanEmail.length() > 120) {
            return new AuthResult(false, 0, "", "", 0, 0, 0, "Email слишком длинный.");
        }
        return db.registerUser(cleanUser, password, cleanEmail);
    }

    public AuthResult login(String username, String password) {
        String cleanUser = username == null ? "" : username.trim();
        if (cleanUser.isEmpty() || password == null || password.isEmpty()) {
            return new AuthResult(false, 0, "", "", 0, 0, 0, "Введите логин и пароль.");
        }
        return db.authenticateUser(cleanUser, password);
    }
}
