package cm.domeni.agriparcelle.infrastructure.storage;

import cm.domeni.agriparcelle.domain.exception.StorageException;
import cm.domeni.agriparcelle.domain.storage.ObjectStorage;
import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@RequiredArgsConstructor
public class S3ObjectStorage implements ObjectStorage {
  private final S3Client s3Client;
  private final String bucket;
  private volatile boolean bucketReady = false;

  @Override
  public String put(String key, byte[] content, String contentType) {
    try {
      ensureBucketExists();
      s3Client.putObject(
          PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).build(),
          RequestBody.fromBytes(content));
      return key;
    } catch (S3Exception exception) {
      throw new StorageException("unable to upload object " + key, exception);
    }
  }

  @Override
  public byte[] get(String key) {
    try {
      return s3Client
          .getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key).build())
          .asByteArray();
    } catch (S3Exception exception) {
      throw new StorageException("unable to download object " + key, exception);
    }
  }

  @Override
  public void delete(String key) {
    try {
      s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    } catch (S3Exception exception) {
      throw new StorageException("unable to delete object " + key, exception);
    }
  }

  private void ensureBucketExists() {
    if (bucketReady) {
      return;
    }
    synchronized (this) {
      if (bucketReady) {
        return;
      }
      try {
        s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        bucketReady = true;
      } catch (NoSuchBucketException exception) {
        createBucketQuietly();
        bucketReady = true;
      } catch (S3Exception exception) {
        if (exception.statusCode() == 404) {
          createBucketQuietly();
          bucketReady = true;
        } else {
          throw exception;
        }
      }
    }
  }

  private void createBucketQuietly() {
    try {
      s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
    } catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException ignored) {
      // Concurrent creation is safe to ignore.
    }
  }
}
