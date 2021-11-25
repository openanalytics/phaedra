package eu.openanalytics.phaedra.datacapture.metrics.internal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import org.hyperic.sigar.NetFlags;
import org.hyperic.sigar.NetInterfaceConfig;
import org.hyperic.sigar.NetInterfaceStat;
import org.hyperic.sigar.Sigar;
import org.hyperic.sigar.SigarException;

public class NetworkMetrics {

	private static Map<String, Long> rxCurrentMap = new HashMap<String, Long>();
	private static Map<String, List<Long>> rxChangeMap = new HashMap<String, List<Long>>();
	private static Map<String, Long> txCurrentMap = new HashMap<String, Long>();
	private static Map<String, List<Long>> txChangeMap = new HashMap<String, List<Long>>();
    
    private long totaltx = 0;
    private long totalrx = 0;
    private long bandwidth = 0;

    public static NetworkMetrics get(Sigar sigar) throws SigarException {
    	NetworkMetrics metrics = new NetworkMetrics();
   		obtainMetrics(sigar, metrics);
    	return metrics;
    }
    
    public long getTotaltx() {
		return totaltx;
	}

	public long getTotalrx() {
		return totalrx;
	}

	public long getBandwidth() {
		return bandwidth;
	}

	private static void obtainMetrics(Sigar sigar, NetworkMetrics metrics) throws SigarException {
		List<Long> speed = new ArrayList<Long>();
        for (String ni : sigar.getNetInterfaceList()) {
            NetInterfaceStat netStat = sigar.getNetInterfaceStat(ni);
            NetInterfaceConfig ifConfig = sigar.getNetInterfaceConfig(ni);
            String hwaddr = null;
            if (!NetFlags.NULL_HWADDR.equals(ifConfig.getHwaddr())) {
                hwaddr = ifConfig.getHwaddr();
            }
            if (hwaddr != null) {
            	speed.add(netStat.getSpeed());
                long rxCurrenttmp = netStat.getRxBytes();
                saveChange(rxCurrentMap, rxChangeMap, hwaddr, rxCurrenttmp, ni);
                long txCurrenttmp = netStat.getTxBytes();
                saveChange(txCurrentMap, txChangeMap, hwaddr, txCurrenttmp, ni);
            }
        }
        
        metrics.totalrx = getMetricData(rxChangeMap) *8;
        metrics.totaltx = getMetricData(txChangeMap) *8;
        metrics.bandwidth = Collections.max(speed);
        
        for (List<Long> l : rxChangeMap.values()) l.clear();
        for (List<Long> l : txChangeMap.values()) l.clear();
	}
	
	private static long getMetricData(Map<String, List<Long>> rxChangeMap) {
        long total = 0;
        for (Entry<String, List<Long>> entry : rxChangeMap.entrySet()) {
            int average = 0;
            for (Long l : entry.getValue()) {
                average += l;
            }
            int size = entry.getValue().size() > 1? entry.getValue().size() : 1;
            total += average / size;
        }
        return total;
    }

    private static void saveChange(Map<String, Long> currentMap,
            Map<String, List<Long>> changeMap, String hwaddr, long current,
            String ni) {
        Long oldCurrent = currentMap.get(ni);
        if (oldCurrent != null) {
            List<Long> list = changeMap.get(hwaddr);
            if (list == null) {
                list = new LinkedList<Long>();
                changeMap.put(hwaddr, list);
            }
            list.add(current - oldCurrent);
        }
        currentMap.put(ni, current);
    }
    
}
