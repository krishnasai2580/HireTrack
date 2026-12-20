package com.hiretrack.service;

/** Backend-only operations against a private object-storage provider. */
public interface PrivateObjectStore {
    void put(String prefix, String key, byte[] content, String contentType);
    byte[] read(String prefix, String key);
    void delete(String prefix, String key);
}
