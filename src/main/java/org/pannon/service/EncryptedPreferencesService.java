package org.pannon.service;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.prefs.Preferences;

public class EncryptedPreferencesService {

    private final Preferences prefs = Preferences.userNodeForPackage(EncryptedPreferencesService.class);

    private static final String GOOGLE_KEY = "google_api_enc";
    private static final String MAPTILER_KEY = "maptiler_api_enc";
    private static final String ORS_KEY = "ors_api_enc";

    // ───────────────────────────────────────────────
    //   Kulcsmentés AES-256-tal
    // ───────────────────────────────────────────────

    public void saveEncrypted(String google, String maptiler, String ors, String password) throws Exception {
        if (password == null || password.isBlank())
            throw new IllegalArgumentException("A jelszó nem lehet üres!");

        prefs.put(GOOGLE_KEY, encrypt(google, password));
        prefs.put(MAPTILER_KEY, encrypt(maptiler, password));
        prefs.put(ORS_KEY, encrypt(ors, password));
    }

    // ───────────────────────────────────────────────
    //   Kulcsbetöltés AES-256 visszafejtéssel
    // ───────────────────────────────────────────────

    public String loadGoogle(String password) throws Exception {
        return decrypt(prefs.get(GOOGLE_KEY, null), password);
    }
    public String loadMaptiler(String password) throws Exception {
        return decrypt(prefs.get(MAPTILER_KEY, null), password);
    }
    public String loadOrs(String password) throws Exception {
        return decrypt(prefs.get(ORS_KEY, null), password);
    }

    // ───────────────────────────────────────────────
    //   Kulcsok törlése (elfelejtett jelszó esetén)
    // ───────────────────────────────────────────────

    public void clearAll() {
        prefs.remove(GOOGLE_KEY);
        prefs.remove(MAPTILER_KEY);
        prefs.remove(ORS_KEY);
    }

    public boolean hasAnyKey() {
        return prefs.get(GOOGLE_KEY, null) != null;
    }

    // ───────────────────────────────────────────────
    //   AES-256 ENCRYPT / DECRYPT
    // ───────────────────────────────────────────────

    private String encrypt(String data, String password) throws Exception {
        if (data == null || data.isBlank()) return "";

        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);

        SecretKeySpec key = deriveKey(password, salt);

        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");

        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        cipher.init(Cipher.ENCRYPT_MODE, key, new IvParameterSpec(iv));

        byte[] enc = cipher.doFinal(data.getBytes(StandardCharsets.UTF_8));

        // format: base64(salt) | base64(iv) | base64(ciphertext)
        return Base64.getEncoder().encodeToString(salt) + ":" +
                Base64.getEncoder().encodeToString(iv) + ":" +
                Base64.getEncoder().encodeToString(enc);
    }

    private String decrypt(String encoded, String password) throws Exception {
        if (encoded == null || encoded.isBlank()) return "";

        String[] parts = encoded.split(":");
        if (parts.length != 3) throw new Exception("Rossz formátum vagy hibás jelszó!");

        byte[] salt = Base64.getDecoder().decode(parts[0]);
        byte[] iv = Base64.getDecoder().decode(parts[1]);
        byte[] data = Base64.getDecoder().decode(parts[2]);

        SecretKeySpec key = deriveKey(password, salt);

        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, key, new IvParameterSpec(iv));

        return new String(cipher.doFinal(data), StandardCharsets.UTF_8);
    }

    private SecretKeySpec deriveKey(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 65536, 256);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] bytes = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(bytes, "AES");
    }
}
