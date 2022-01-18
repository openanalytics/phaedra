package eu.openanalytics.phaedra.model.subwell.data;

import java.io.IOException;
import java.nio.channels.SeekableByteChannel;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import eu.openanalytics.phaedra.base.util.reflect.ReflectionUtils;
import net.java.truevfs.comp.zip.ZipEntry;
import net.java.truevfs.comp.zip.ZipFile;

public class S3ObjectZipIndex {

	private long[] offsets;
	private long[] sizes;
	
	public static S3ObjectZipIndex of(SeekableByteChannel channel) throws IOException {
		S3ObjectZipIndex index = new S3ObjectZipIndex();
		index.parse(channel);
		return index;
	}
	
	public void parse(SeekableByteChannel channel) throws IOException {
		@SuppressWarnings("resource") // No the channel is not closed, it's going to be reused later on!
		ZipFile zipFile = new ZipFile(channel);
		
		Map<Integer, Long> offsetMap = new HashMap<>();
		Map<Integer, Long> sizeMap = new HashMap<>();
		Pattern namePattern = Pattern.compile("(\\d+)\\.bin");
		
		int highestWellNr = 0;
		Enumeration<? extends ZipEntry> zipEntries = zipFile.entries();
		while (zipEntries.hasMoreElements()) {
			ZipEntry entry = zipEntries.nextElement();
			if (entry.isDirectory()) continue;
			Matcher matcher = namePattern.matcher(entry.getName());
			if (matcher.matches()) {
				if (entry.getMethod() != ZipEntry.STORED) throw new IOException("Only ZIP files with method STORED (no compression) are supported.");
				int wellNr = Integer.parseInt(matcher.group(1));
				if (wellNr > highestWellNr) highestWellNr = wellNr;
				
				// get(Raw)Offset: This is the reason we use TrueVFS instead of java.util.zip.
				long offset = ((long)ReflectionUtils.invoke("getOffset", entry));
				offset += 30L + (long)(entry.getName().length());
				
				offsetMap.put(wellNr, offset);
				sizeMap.put(wellNr, entry.getSize());
			}
		}
		
		offsets = new long[highestWellNr];
		sizes = new long[highestWellNr];
		for (Integer wellNr: offsetMap.keySet()) {
			offsets[wellNr-1] = offsetMap.get(wellNr);
			sizes[wellNr-1] = sizeMap.get(wellNr);
		}
		
		channel.position(0);
	}
	
	public long getOffset(int wellNr) {
		if (wellNr > offsets.length) return -1;
		return offsets[wellNr-1];
	}
	
	public long getSize(int wellNr) {
		if (wellNr > sizes.length) return -1;
		return sizes[wellNr-1];
	}
}
