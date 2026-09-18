package com.github.habench.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

public final class JsonUtil {
  private static final Gson GSON = new GsonBuilder().create();

  private JsonUtil() {}

  public static String toJson(Object obj) {
    return GSON.toJson(obj);
  }

  public static <T> T fromJson(String json, Class<T> clazz) {
    return GSON.fromJson(json, clazz);
  }

  public static <T> T fromJson(String json, Type type) {
    return GSON.fromJson(json, type);
  }

  public static String readBody(Reader reader) throws IOException {
    StringBuilder sb = new StringBuilder();
    BufferedReader br = reader instanceof BufferedReader ? (BufferedReader) reader : new BufferedReader(reader);
    String line;
    while ((line = br.readLine()) != null) {
      sb.append(line);
    }
    return sb.toString();
  }

  public static byte[] loadClasspathResource(String path) throws IOException {
    InputStream in = JsonUtil.class.getClassLoader().getResourceAsStream(path);
    if (in == null) {
      return null;
    }
    try {
      byte[] buf = new byte[8192];
      int n;
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
      while ((n = in.read(buf)) >= 0) {
        out.write(buf, 0, n);
      }
      return out.toByteArray();
    } finally {
      in.close();
    }
  }
}
