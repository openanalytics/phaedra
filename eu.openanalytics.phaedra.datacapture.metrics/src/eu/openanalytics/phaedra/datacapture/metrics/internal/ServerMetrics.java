package eu.openanalytics.phaedra.datacapture.metrics.internal;

import org.hyperic.sigar.CpuPerc;
import org.hyperic.sigar.FileSystemUsage;
import org.hyperic.sigar.Mem;
import org.hyperic.sigar.Sigar;
import org.hyperic.sigar.SigarException;

public class ServerMetrics {

	private long diskSizeTotal = 0;
	private long diskSizeUsed = 0;
	
	private long physicalMemTotal = 0;
	private long physicalMemUsed = 0;
	
	private double cpuUsed = 0;
	
	private long heapSizeTotal = 0;
	private long heapSizeUsed = 0;
	
	public static ServerMetrics get(Sigar sigar) throws SigarException {
		ServerMetrics metrics = new ServerMetrics();
	
		FileSystemUsage fileSystemUsage = sigar.getFileSystemUsage(System.getProperty("java.io.tmpdir"));
		metrics.diskSizeTotal = fileSystemUsage.getTotal();
		metrics.diskSizeUsed =  fileSystemUsage.getUsed();
		
		Mem	physicalMemory = sigar.getMem();
		metrics.physicalMemTotal = physicalMemory.getRam() * 1024 * 1024;
		metrics.physicalMemUsed = physicalMemory.getActualUsed();

		CpuPerc	cpu = sigar.getCpuPerc();
		metrics.cpuUsed = cpu.getCombined() * 100;
		
		Runtime runtime = Runtime.getRuntime();
		metrics.heapSizeTotal = runtime.totalMemory(); 
		metrics.heapSizeUsed = metrics.heapSizeTotal - runtime.freeMemory();
		
		return metrics;
	}

	public long getDiskSizeTotal() {
		return diskSizeTotal;
	}

	public long getDiskSizeUsed() {
		return diskSizeUsed;
	}

	public long getPhysicalMemTotal() {
		return physicalMemTotal;
	}

	public long getPhysicalMemUsed() {
		return physicalMemUsed;
	}

	public double getCpuUsed() {
		return cpuUsed;
	}

	public long getHeapSizeTotal() {
		return heapSizeTotal;
	}

	public long getHeapSizeUsed() {
		return heapSizeUsed;
	}

}
