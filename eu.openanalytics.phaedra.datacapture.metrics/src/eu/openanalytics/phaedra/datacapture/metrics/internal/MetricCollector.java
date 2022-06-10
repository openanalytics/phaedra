package eu.openanalytics.phaedra.datacapture.metrics.internal;

import java.util.Date;

import org.hyperic.sigar.Sigar;
import org.hyperic.sigar.SigarException;

import eu.openanalytics.phaedra.base.environment.Screening;
import eu.openanalytics.phaedra.base.util.misc.EclipseLog;
import eu.openanalytics.phaedra.datacapture.DataCaptureService;
import eu.openanalytics.phaedra.datacapture.metrics.Activator;
import eu.openanalytics.phaedra.datacapture.metrics.internal.dao.ServerMetricDAO;
import eu.openanalytics.phaedra.datacapture.metrics.model.ServerMetric;

public class MetricCollector {
	
	private long timeInterval;
	
	private Sigar sigar;
	private ServerMetricDAO serverMetricDAO;

	private volatile boolean running;
	private volatile Thread currentCollectorThread;
	
	private static MetricCollector instance = new MetricCollector();
	
	private MetricCollector() {
		// Hidden constructor
		timeInterval = 5 * 60000;
		sigar = new Sigar();
//		running = false;
		serverMetricDAO = new ServerMetricDAO();
		startCollecting();
	}
	
	public static MetricCollector getInstance() {
		return instance;
	}
	
	public void startCollecting() {
		if (!running) {
			currentCollectorThread = new Thread(new Collector(), "ServerMetricsCollector");
			currentCollectorThread.setDaemon(true);
			currentCollectorThread.start();
			running = true;
		}
    }
	
	public void stopCollecting() {
		running = false;
		if (currentCollectorThread != null) currentCollectorThread.interrupt();
    }
	
	public boolean isCollecting() {
		return running;
	}
	
	public void setTimeInterval(long milliseconds) {
		timeInterval = Math.max(milliseconds,  1000);
	}
	
	public long getTimeInterval() {
		return timeInterval;
	}
	
	public ServerMetric collectNow() throws SigarException {
		ServerMetric metrics = new ServerMetric();
		metrics.setTimestamp(new Date(System.currentTimeMillis()));
		
		ServerMetrics serverMetrics = ServerMetrics.get(sigar);
		metrics.setCpu(serverMetrics.getCpuUsed());
		metrics.setDiskUsage(serverMetrics.getDiskSizeUsed());
		metrics.setDiskTotal(serverMetrics.getDiskSizeTotal());
		metrics.setRamUsage(serverMetrics.getPhysicalMemUsed());
		metrics.setRamTotal(serverMetrics.getPhysicalMemTotal());
		metrics.setTotalHeapSize(serverMetrics.getHeapSizeTotal());
		metrics.setHeapUsage(serverMetrics.getHeapSizeUsed());

		NetworkMetrics networkMetrics = NetworkMetrics.get(sigar);
		metrics.setUploadSpeed(networkMetrics.getTotaltx());
		metrics.setDownloadSpeed(networkMetrics.getTotalrx());
		metrics.setBandwidth(networkMetrics.getBandwidth());
		
		DataCaptureService dataCaptureService = DataCaptureService.getInstance();
		metrics.setDcServerId(dataCaptureService.getServerId());
		
		return metrics;
	}
	
	private class Collector implements Runnable {
		@Override
		public void run() {
			EclipseLog.info("Starting collection of server metrics.",  Activator.PLUGIN_ID);
			int errorCount = 0;
			
			while (running) {
				try {
					if (DataCaptureService.getInstance().hasRunningJobs()) {
						int minTimeInterval = Integer.getInteger(Screening.getEnvironment().getConfig().getValue("dc.collect.metric.interval.min"), 10000);
						setTimeInterval(minTimeInterval);
					} else {
						int maxTimeInterval = Integer.getInteger(Screening.getEnvironment().getConfig().getValue("dc.collect.metric.interval.max"), 1800000);
						setTimeInterval(maxTimeInterval);
					}
					
					ServerMetric metrics = collectNow();
					serverMetricDAO.insertValue(metrics);
					errorCount = 0;
				} catch (Exception e) {
					EclipseLog.error("Failed to obtain server metrics", e, Activator.PLUGIN_ID);
					errorCount++;
					
					if (errorCount >= 5) {
						EclipseLog.error("Failed to obtain server metrics 5 times in a row, aborting collector thread...", null, Activator.PLUGIN_ID);
						stopCollecting();
					}
				}
				
				try {
					Thread.sleep(timeInterval);
				} catch (InterruptedException e) {}
			}
		}
	}
}
