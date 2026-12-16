package cm.domeni.agriparcelle.domain.storage;

public interface ObjectStorage {

  String put(String key, byte[] content, String contentType);

  byte[] get(String key);

  void delete(String key);
}
