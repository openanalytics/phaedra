package eu.openanalytics.phaedra.model.subwell;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.eclipse.core.runtime.IProgressMonitor;

import eu.openanalytics.phaedra.base.cache.CacheService;
import eu.openanalytics.phaedra.base.environment.IEnvironment;
import eu.openanalytics.phaedra.base.environment.Screening;
import eu.openanalytics.phaedra.base.util.CollectionUtils;
import eu.openanalytics.phaedra.base.util.misc.EclipseLog;
import eu.openanalytics.phaedra.model.plate.PlateService;
import eu.openanalytics.phaedra.model.plate.util.PlateUtils;
import eu.openanalytics.phaedra.model.plate.vo.Plate;
import eu.openanalytics.phaedra.model.plate.vo.Well;
import eu.openanalytics.phaedra.model.protocol.ProtocolService;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
import eu.openanalytics.phaedra.model.protocol.vo.ProtocolClass;
import eu.openanalytics.phaedra.model.protocol.vo.SubWellFeature;
import eu.openanalytics.phaedra.model.subwell.cache.SubWellDataCache;
import eu.openanalytics.phaedra.model.subwell.data.DataSourceFactory;
import eu.openanalytics.phaedra.model.subwell.data.ISubWellDataSource;

/**
 * API for interaction with subwell data. This includes retrieving data and writing or updating data.
 * Subwell data can either be numeric (32bit floating point) or text (String of any length).
 * <p>
 * For performance reasons, subwell data is always returned in arrays. There is one array per well
 * per feature, and the length of the array is equal to the number of subwell items in that well.
 * The array is sorted, so that the id of the subwell item is equal to its index in the array.
 * </p>
 * <p>
 * All data that is retrieved once, is cached for future lookups.
 * See {@link CacheService} for more information about caching.
 * </p>
 */
public class SubWellService  {

	private static SubWellService instance = new SubWellService();

	private String primaryDataSourceType;
	private Map<String, ISubWellDataSource> dataSources;
	
	private SubWellDataCache cache;

	private SubWellService() {
		// Hidden constructor.
		
		IEnvironment env = Screening.getEnvironment();
		primaryDataSourceType = "hdf5";
		if (Boolean.valueOf(env.getConfig().getValue(env.getName(), "fs", "subwelldata"))) primaryDataSourceType = "s3";
		else if (Boolean.valueOf(env.getConfig().getValue(env.getName(), "db", "subwelldata"))) primaryDataSourceType = "db";
		
		dataSources = new HashMap<>();
		ISubWellDataSource primaryDataSource = DataSourceFactory.loadDataSource(primaryDataSourceType);
		dataSources.put(primaryDataSourceType, primaryDataSource);
		
		cache = new SubWellDataCache();
		EclipseLog.info("Using " + primaryDataSource.getClass().getName(), Activator.getContext().getBundle());
	}

	public static SubWellService getInstance() {
		return instance;
	}

	private ISubWellDataSource getDataSource(Plate plate) {
		String dsType = PlateService.getInstance().getPlateProperty(plate, "SubWellDataSource");
		if (dsType == null || dsType.trim().isEmpty()) dsType = primaryDataSourceType;
		
		ISubWellDataSource ds = dataSources.get(dsType);
		if (ds == null) {
			ds = DataSourceFactory.loadDataSource(dsType);
			dataSources.put(dsType, ds);
		}
		
		return ds;
	}
	
	// Note: used by DC to determine which file store type to use
	public boolean isHDF5DataSource() {
		return "hdf5".equalsIgnoreCase(primaryDataSourceType);
	}

	/**
	 * Get a sample subwell feature that has at least one point of subwell data.
	 * This can be used to determine the count of subwell items in a well, as all
	 * features should have the same amount of data for any given well.
	 * 
	 * @param well The well to retrieve a sample feature for.
	 * @return A sample feature, or null if no feature has data for this well.
	 */
	public SubWellFeature getSampleFeature(Well well) {
		if (well == null) return null;
		
		for (SubWellFeature f: ProtocolUtils.getProtocolClass(well).getSubWellFeatures()) {
			if (f.isNumeric()) {
				float[] data = getNumericData(well, f);
				if (data != null && data.length > 0) return f;
			} else {
				String[] data = getStringData(well, f);
				if (data != null && data.length > 0) return f;
			}
		}
		return null;
	}

	/**
	 * Get the data of a feature for a well, be it text or numeric.
	 * 
	 * @param well The well to retrieve data for.
	 * @param feature The subwell feature to retrieve data for.
	 * @return The data, either a String array, a float array, or null.
	 */
	public Object getData(Well well, SubWellFeature feature) {
		if (well == null || feature == null) return null;

		if (feature.isNumeric()) return getNumericData(well, feature);
		else return getStringData(well, feature);
	}

	/**
	 * Get the numeric data of a feature for a well.
	 * 
	 * @param well The well to retrieve data for.
	 * @param feature The name of the subwell feature to retrieve data for.
	 * @return The numeric data, or null if the well has no data for this feature.
	 */
	public Object getNumericData(Well well, String feature) {
		ProtocolClass pClass = PlateUtils.getProtocolClass(well);
		SubWellFeature f = ProtocolUtils.getSubWellFeatureByName(feature, pClass);
		return getNumericData(well, f);
	}

	/**
	 * Get the numeric data of a feature for a well.
	 * 
	 * @param well The well to retrieve data for.
	 * @param feature The subwell feature to retrieve data for.
	 * @return The numeric data, or null if the well has no data for this feature.
	 */
	public float[] getNumericData(Well well, SubWellFeature feature) {
		if (cache.isCached(well, feature)) {
			if (cache.isNumeric(well, feature)) return cache.getNumericData(well, feature);
			else return null;
		}
		float[] data = getDataSource(well.getPlate()).getNumericData(well, feature);
		cache.putData(well, feature, data);
		return data;
	}

	/**
	 * Load a set of 2-dimensional (single-cell, timepoint-based) subwell data.
	 * 
	 * @deprecated Phaedra does not fully support 2D subwell data.
	 * @param well The well to retrieve data for.
	 * @param feature The subwell feature to retrieve data for.
	 * @return The 2D numeric data, or null if the well has no 2D data for this feature.
	 */
	/**
	 * Get the String data of a feature for a well.
	 * 
	 * @param well The well to retrieve data for.
	 * @param feature The name of the subwell feature to retrieve data for.
	 * @return The String data, or null if the well has no data for this feature.
	 */
	public Object getStringData(Well well, String feature) {
		ProtocolClass pClass = PlateUtils.getProtocolClass(well);
		SubWellFeature f = ProtocolUtils.getSubWellFeatureByName(feature, pClass);
		return getStringData(well, f);
	}

	/**
	 * Get the String data of a feature for a well.
	 * 
	 * @param well The well to retrieve data for.
	 * @param feature The subwell feature to retrieve data for.
	 * @return The String data, or null if the well has no data for this feature.
	 */
	public String[] getStringData(Well well, SubWellFeature feature) {
		if (cache.isCached(well, feature)) {
			if (!cache.isNumeric(well, feature)) return cache.getStringData(well, feature);
			else return null;
		}
		String[] data = getDataSource(well.getPlate()).getStringData(well, feature);
		cache.putData(well, feature, data);
		return data;
	}

	/**
	 * Get the number of subwell items for a given well.
	 * 
	 * @param well The well whose number of subwell items should be retrieved.
	 * @return The number of subwell items in the well, possibly 0.
	 */
	public int getNumberOfCells(Well well) {
		ProtocolClass pClass = ProtocolUtils.getProtocolClass(well);
		
		Predicate<SubWellFeature> hasCachedData = f -> 
			ProtocolService.streamableList(well.getPlate().getWells()).stream().anyMatch(w -> 
				cache.isCached(w, f) && CollectionUtils.length(getData(w, f)) > 0);
		
		// First, try looking in the cached data.
		for (SubWellFeature feature : pClass.getSubWellFeatures()) {
			if (cache.isCached(well, feature) && hasCachedData.test(feature)) {
				return CollectionUtils.length(getData(well, feature));
			}
		}
		
		// Then, try preloading features whole-plate and look in the resulting cached data.
		for (SubWellFeature feature : pClass.getSubWellFeatures()) {
			preloadData(well.getPlate().getWells(), Collections.singletonList(feature), null);
			if (hasCachedData.test(feature)) {
				return CollectionUtils.length(getData(well, feature));
			}
		}
		
		// Last resort: ask the data source for a count (may be expensive).
		return getDataSource(well.getPlate()).getNrCells(well);
	}

	/**
	 * Preload the data for a set of wells and a set of features.
	 * The data will be cached so that future lookups will be very fast.
	 * This may offer better performance than loading the data one well or one feature at a time.
	 * 
	 * @param wells The wells to preload data for.
	 * @param features The features to preload data for.
	 * @param monitor A progress monitor that will be updated during the load (optional)
	 */
	public void preloadData(List<Well> wells, List<SubWellFeature> features, IProgressMonitor monitor) {
		Set<Well> wellsToLoad = new HashSet<>();
		for (Well well: wells) {
			for (SubWellFeature feature: features) {
				if (!cache.isCached(well, feature)) wellsToLoad.add(well);
			}
		}
		if (wellsToLoad.isEmpty()) return;
		
		Map<Plate, List<Well>> groupedWells = wellsToLoad.stream().collect(Collectors.groupingBy(Well::getPlate));
		for (Plate plate: groupedWells.keySet()) {
			getDataSource(plate).preloadData(groupedWells.get(plate), features, cache, monitor);
		}
	}

	/**
	 * Duplicate the subwell data from one plate to another.
	 * If the target plate already has subwelldata, an error will be thrown.
	 * 
	 * @param from The source plate
	 * @param to The target plate
	 */
	public void cloneData(Plate from, Plate to) {
		getDataSource(from).cloneData(from, to);
	}
	
	/**
	 * Update the subwell data for a set of wells in a single transaction.
	 * 
	 * @param dataMap The map of data to update, containing an array of data (String or float) per well.
	 * @param feature The subwell feature that the data belongs to.
	 * @throws IOException If the update transaction fails for any reason.
	 */
	public void updateData(Map<Well, Object> dataMap, SubWellFeature feature) throws IOException {
		if (feature == null || dataMap.isEmpty()) return;
		Map<SubWellFeature, Map<Well, Object>> data = new HashMap<>();
		data.put(feature, dataMap);
		updateData(data);
	}

	/**
	 * Update the subwell data for a set of wells and features in a single transaction.
	 * 
	 * @param data The map of data to update, containing a sub-map per feature. The sub-map contains
	 * an array of data (String or float) per well.
	 * @throws IOException If the update transaction fails for any reason.
	 */
	public void updateData(Map<SubWellFeature, Map<Well, Object>> data) throws IOException {
		if (data == null) return;
		
		// Find out how many different plates are in the dataset
		List<Plate> plates = data.values().stream().flatMap(m -> m.keySet().stream()).map(Well::getPlate).distinct().collect(Collectors.toList());
		
		for (Plate plate: plates) {
			Map<SubWellFeature, Map<Well, Object>> dataPerPlate = new HashMap<SubWellFeature, Map<Well,Object>>();
			
			for (SubWellFeature f: data.keySet()) {
				// Copy data, but only for the current plate
				Map<Well,Object> src = data.get(f);
				Map<Well,Object> dest = new HashMap<Well, Object>();
				
				src.keySet().stream().filter(w -> w.getPlate().equals(plate)).forEach(w -> dest.put(w, src.get(w)));
				dataPerPlate.put(f, dest);
			}
			
			getDataSource(plate).updateData(dataPerPlate);
		}
		
		for (SubWellFeature f: data.keySet()) {
			for (Well w: data.get(f).keySet()) {
				removeFromCache(w, f);
			}
		}
	}

	/**
	 * Remove all subwell data for a given plate and feature from the cache.
	 * 
	 * @param plate The plate whose data will be cleared from the cache.
	 * @param feature The feature whose data will be cleared from the cache.
	 */
	public void removeFromCache(Plate plate, SubWellFeature feature) {
		for (Well well: plate.getWells()) {
			removeFromCache(well, feature);
		}
	}

	/**
	 * Remove all subwell data for a given well and feature from the cache.
	 * 
	 * @param well The well whose data will be cleared from the cache.
	 * @param feature The feature whose data will be cleared from the cache.
	 */
	public void removeFromCache(Well well, SubWellFeature feature) {
		cache.removeData(well, feature);
	}
}