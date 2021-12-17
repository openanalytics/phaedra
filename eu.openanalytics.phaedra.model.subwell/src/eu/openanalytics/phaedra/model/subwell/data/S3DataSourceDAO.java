package eu.openanalytics.phaedra.model.subwell.data;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.AmazonS3Exception;
import com.amazonaws.services.s3.model.DeleteObjectsRequest;
import com.amazonaws.services.s3.model.GetObjectRequest;
import com.amazonaws.services.s3.model.ListObjectsV2Request;
import com.amazonaws.services.s3.model.ListObjectsV2Result;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import com.amazonaws.services.s3.model.S3ObjectSummary;
import com.amazonaws.services.s3.transfer.TransferManager;
import com.amazonaws.services.s3.transfer.TransferManagerBuilder;
import com.amazonaws.services.s3.transfer.Upload;

import eu.openanalytics.phaedra.base.environment.Screening;
import eu.openanalytics.phaedra.base.fs.FSInterface;
import eu.openanalytics.phaedra.base.fs.SecureFileServer;
import eu.openanalytics.phaedra.base.util.reflect.ReflectionUtils;

public class S3DataSourceDAO {

	private AmazonS3 s3Client;
	
	private TransferManager transferMgr;
	
	private int uploadMaxTries;
	
	private int uploadRetryDelayMs;
	
	private String bucketName;
	private String keyPrefix;
	
	private boolean enableSSE;
	
	public void init() {
		// Obtain the S3 client and bucket name from the FS interface.
		SecureFileServer fs = Screening.getEnvironment().getFileServer();
		FSInterface fsInterface = ReflectionUtils.getFieldObject(fs, "fsInterface", FSInterface.class);
		s3Client = ReflectionUtils.getFieldObject(fsInterface, "s3", AmazonS3.class);
		bucketName = ReflectionUtils.getFieldObject(fsInterface, "bucketName", String.class);
		enableSSE = true;
		
		keyPrefix = Screening.getEnvironment().getConfig().getValue("subwelldata.s3.prefix");
		if (keyPrefix == null) keyPrefix = "";
		keyPrefix = keyPrefix.trim();
		if (!keyPrefix.isEmpty() && !keyPrefix.endsWith("/")) keyPrefix += "/";
		
		uploadMaxTries = 5;
		uploadRetryDelayMs = 1000;
		
		if (!s3Client.doesBucketExist(bucketName)) {
			s3Client.createBucket(bucketName);
		}
		
		transferMgr = TransferManagerBuilder
				.standard()
				.withS3Client(s3Client)
				.build();
	}
	
	public void close() {
		transferMgr.shutdownNow(false);
	}
	
	public float[] readSingleWellArray(long measId, String column, int wellNr) throws IOException {
		String path = String.format("subwelldata/%d/%s.zip", measId, column);
		SecureFileServer fs = Screening.getEnvironment().getFileServer();
		
		try (SeekableByteChannel channel = fs.getChannel(path, "r")) {
			S3ObjectZipIndex zipIndex = S3ObjectZipIndex.of(channel);
			long offset = zipIndex.getOffset(wellNr);
			long size = zipIndex.getSize(wellNr);
			if (offset < 0 || size <= 0) return null;
			
			ByteBuffer buffer = ByteBuffer.allocate((int) size);
			channel.position(offset);
			channel.read(buffer);
			
			float[] data = (float[]) deserializeObjectFromStream(new ByteArrayInputStream(buffer.array()));
			return data;
		}
	}
	
	public Map<Integer, float[]> readMultiWellArray(long measId, String column) throws IOException {
		String path = String.format("subwelldata/%d/%s.zip", measId, column);
		SecureFileServer fs = Screening.getEnvironment().getFileServer();
		
		Map<Integer, float[]> data = new HashMap<>();

		try (SeekableByteChannel channel = fs.getChannel(path, "r")) {
			S3ObjectZipIndex zipIndex = S3ObjectZipIndex.of(channel);
			
			ByteBuffer buffer = ByteBuffer.allocate((int) channel.size());
			channel.read(buffer);
			byte[] objectBytes = buffer.array();

			int wellNr = 1;
			long offset = zipIndex.getOffset(wellNr);
			while (offset != -1) {
				long size = zipIndex.getSize(wellNr);
				if (size > 0)  {
					float[] dataForWell = (float[]) deserializeObjectFromStream(new ByteArrayInputStream(objectBytes, (int) offset, (int) size));
					data.put(wellNr, dataForWell);
				}
				offset = zipIndex.getOffset(wellNr);
			}
		}
		
		return data;
	}
	
	
	
	
	
//	public String[] listMeasObjects(long measId, String prefix) throws IOException {
//		String s3Prefix = makeS3Key(measId, prefix);
//		List<S3ObjectSummary> objects = new ArrayList<>();
//
//		String continuationToken = null;
//		do {
//			ListObjectsV2Request req = new ListObjectsV2Request();
//			req.setBucketName(bucketName);
//			req.setPrefix(s3Prefix);
//			if (continuationToken != null) req.setContinuationToken(continuationToken);
//			
//			ListObjectsV2Result results = s3Client.listObjectsV2(req);
//			objects.addAll(results.getObjectSummaries());
//			continuationToken = (results.isTruncated()) ? results.getContinuationToken() : null;
//		} while (continuationToken != null);
//		
//		return objects.stream().map(o -> unmakeS3Key(o.getKey())).toArray(i -> new String[i]);
//	}
//	
//	public boolean measObjectExists(long measId, String key) throws IOException {
//		String s3key = makeS3Key(measId, key);
//		return s3Client.doesObjectExist(bucketName, s3key);
//	}
//	
//	public Object getMeasObject(long measId, String key) throws IOException {
//		String s3key = makeS3Key(measId, key);
//		GetObjectRequest request = new GetObjectRequest(bucketName, s3key);
//		try (
//			S3Object object = s3Client.getObject(request);
//			S3ObjectInputStream input = object.getObjectContent();
//		) {
//			return deserializeObjectFromStream(input);
//		} catch (AmazonS3Exception e) {
//			throw new IOException(e);
//		}
//	}
//
//	public void putMeasObject(long measId, String key, Object value) throws IOException {
//		String s3key = makeS3Key(measId, key);
//		
//		// Serialize the object and write it into a temporary file.
//		byte[] objectBytes = serializeObject(value);
//		File tempFile = File.createTempFile("meas-data", null);
//		try (OutputStream out = new FileOutputStream(tempFile)) {
//			out.write(objectBytes);
//			out.flush();
//		}
//		
//		// By using a file instead of a stream, TransferManager can optimize the upload: multipart parallel uploads with auto-retrying.
//		// Still, additional retrying is applied here to deal with 400 (Request Timeout) errors which are not retried by the TransferManager.
//		Exception caughtException = null;
//		try {
//			int currentTry = 1;
//			while (currentTry <= uploadMaxTries) {
//				try {
//					PutObjectRequest req = new PutObjectRequest(bucketName, s3key, tempFile);
//					ObjectMetadata metadata = new ObjectMetadata();
//					metadata.setContentLength(tempFile.length());
//					if (enableSSE) metadata.setSSEAlgorithm(ObjectMetadata.AES_256_SERVER_SIDE_ENCRYPTION);
//					req.setMetadata(metadata);
//					
//					Upload upload = transferMgr.upload(req);
//					upload.waitForCompletion();
//					return;
//				} catch (Exception e) {
//					caughtException = e;
//					if (uploadRetryDelayMs > 0) {
//						try { Thread.sleep(uploadRetryDelayMs); } catch (InterruptedException ie) {}
//					}
//					currentTry++;
//				}
//			}
//		} finally {
//			tempFile.delete();
//		}
//		throw new IOException(String.format("Failed to upload data to S3 for meas %d and key %s", measId, key), caughtException);		
//	}
//
//	public void deleteMeasObject(long measId, String key) throws IOException {
//		String s3key = makeS3Key(measId, key);
//		s3Client.deleteObject(bucketName, s3key);
//	}
//
//	public void deleteMeasObjects(long measId, String[] keys) throws IOException {
//		String[] s3Keys = Arrays.stream(keys).map(k -> makeS3Key(measId, k)).toArray(i -> new String[i]);
//		// Split the keys into groups of 1000 (the max of DeleteObjectsRequest).
//		List<String[]> keySets = splitArray(s3Keys, 1000);
//		keySets.stream().parallel().forEach(ks -> {
//			DeleteObjectsRequest req = new DeleteObjectsRequest(bucketName).withKeys(ks);
//			s3Client.deleteObjects(req);
//		});
//	}

	/**
	 * Non-public
	 * **********
	 */
	
	private String makeS3Key(long measId, String objectKey) {
		if (objectKey == null) throw new IllegalArgumentException("Null object key specified");
		
		StringBuilder sb = new StringBuilder();
		sb.append(keyPrefix);
		sb.append(reverse(measId));
		sb.append("/");
		sb.append(objectKey);
		return sb.toString();
	}
	
	private String unmakeS3Key(String s3Key) {
		String substring = s3Key.substring(keyPrefix.length());
		return substring.substring(substring.indexOf('/') + 1);
	}
	
	private String reverse(long measId) {
		StringBuilder sb = new StringBuilder();
		sb.append(measId);
		sb.reverse();
		return sb.toString();
	}
	
	private byte[] serializeObject(Object o) throws IOException {
		byte[] bytes = null;
		try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {
			ObjectOutputStream oos = new ObjectOutputStream(os);
			oos.writeObject(o);
			oos.flush();
			bytes = os.toByteArray();
		}
		return bytes;
	}
	
	private Object deserializeObjectFromStream(InputStream input) throws IOException {
		ObjectInputStream ois = new ObjectInputStream(input);
		Object object = null;
		try {
			object = ois.readObject();
		} catch (ClassNotFoundException e) {
			throw new RuntimeException(e);
		}
		return object;
	}

	private <T> List<T[]> splitArray(T[] items, int maxSubArraySize) {
		List<T[]> result = new ArrayList<T[]>();
		if (items == null || items.length == 0) {
			return result;
		}

		int from = 0;
		int to = 0;
		int slicedItems = 0;
		while (slicedItems < items.length) {
			to = from + Math.min(maxSubArraySize, items.length - to);
			T[] slice = Arrays.copyOfRange(items, from, to);
			result.add(slice);
			slicedItems += slice.length;
			from = to;
		}
		return result;
	}
}
