package eu.openanalytics.phaedra.datacapture.metrics.model;

import java.util.Date;

public class ServerMetric {

	private long id;
	private Date timestamp;
	
	private long diskUsage;
	private long diskTotal;
	
	private long ramUsage;
	private long ramTotal;
	
	private double cpu;
	
	private long totalHeapSize;
	private long heapUsage; 
	
	private long downloadSpeed;
	private long uploadSpeed;

	private long bandwidth;
	
	private String dcServerId;
	
	public ServerMetric() {
	}

	public long getId() {
		return id;
	}
	
	public void setId(long id) {
		this.id = id;
	}
	
	public Date getTimestamp() {
		return timestamp;
	}
	
	public void setTimestamp(Date timestamp) {
		this.timestamp = timestamp;
	}
	
	public long getDiskUsage() {
		return diskUsage;
	}
	
	public void setDiskUsage(long diskUsage) {
		this.diskUsage = diskUsage;
	}
	
	public long getDiskTotal() {
		return diskTotal;
	}
	
	public void setDiskTotal(long diskTotal) {
		this.diskTotal = diskTotal;
	}
	
	public long getRamUsage() {
		return ramUsage;
	}
	
	public void setRamUsage(long ramUsage) {
		this.ramUsage = ramUsage;
	}
	
	public long getRamTotal() {
		return ramTotal;
	}
	
	public void setRamTotal(long ramTotal) {
		this.ramTotal = ramTotal;
	}
	
	public double getCpu() {
		return cpu;
	}
	
	public void setCpu(double cpu) {
		this.cpu = cpu;
	}
	
	public long getTotalHeapSize() {
		return totalHeapSize;
	}

	public void setTotalHeapSize(long totalHeapSize) {
		this.totalHeapSize = totalHeapSize;
	}

	public long getHeapUsage() {
		return heapUsage;
	}

	public void setHeapUsage(long heapUsage) {
		this.heapUsage = heapUsage;
	}

	public long getDownloadSpeed() {
		return downloadSpeed;
	}
	
	public void setDownloadSpeed(long downloadSpeed) {
		this.downloadSpeed = downloadSpeed;
	}
	
	public long getUploadSpeed() {
		return uploadSpeed;
	}
	
	public void setUploadSpeed(long uploadSpeed) {
		this.uploadSpeed = uploadSpeed;
	}
	
	public long getBandwidth() {
		return bandwidth;
	}
	
	public void setBandwidth(long bandwidth) {
		this.bandwidth = bandwidth;
	}

	public String getDcServerId() {
		return dcServerId;
	}

	public void setDcServerId(String dcServerId) {
		this.dcServerId = dcServerId;
	}
}
