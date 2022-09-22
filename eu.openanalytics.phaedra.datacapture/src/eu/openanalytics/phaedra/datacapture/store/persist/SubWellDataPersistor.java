package eu.openanalytics.phaedra.datacapture.store.persist;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import eu.openanalytics.phaedra.base.environment.GenericEntityService;
import eu.openanalytics.phaedra.base.fs.store.IFileStore;
import eu.openanalytics.phaedra.base.util.misc.EclipseLog;
import eu.openanalytics.phaedra.calculation.CalculationService;
import eu.openanalytics.phaedra.calculation.CalculationService.CalculationTrigger;
import eu.openanalytics.phaedra.datacapture.Activator;
import eu.openanalytics.phaedra.datacapture.DataCaptureException;
import eu.openanalytics.phaedra.datacapture.store.DefaultDataCaptureStore;
import eu.openanalytics.phaedra.model.plate.util.PlateUtils;
import eu.openanalytics.phaedra.model.plate.vo.Plate;
import eu.openanalytics.phaedra.model.plate.vo.Well;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
import eu.openanalytics.phaedra.model.protocol.vo.ProtocolClass;
import eu.openanalytics.phaedra.model.protocol.vo.SubWellFeature;
import eu.openanalytics.phaedra.model.subwell.SubWellService;
import eu.openanalytics.phaedra.validation.ValidationService.WellStatus;


public class SubWellDataPersistor extends BaseDataPersistor {

	private boolean hasSubwellData = false;
	
	@Override
	public void persist(IFileStore store, Plate plate) throws DataCaptureException, IOException {
		String[] keys = getNames(store, DefaultDataCaptureStore.WELL_SWDATA_PREFIX);
		String[] featureNames = Arrays.stream(keys)
				.map(key -> key.substring(key.indexOf('.') + 1))
				.distinct().toArray(i -> new String[i]);
		String[] wellIds = Arrays.stream(keys)
				.map(key -> key.substring(0, key.indexOf('.')))
				.distinct().toArray(i -> new String[i]);
		
		// Run this in a EM-locked block to avoid JPA concurrency issues.
		final Map<String, SubWellFeature> featureMapping = new HashMap<>();
		GenericEntityService.getInstance().runInLock(() -> {
			// Create a mapping of all known feature names for this protocol class.
			ProtocolClass pClass = ProtocolUtils.getProtocolClass(plate);
			for (String fName: featureNames) {
				SubWellFeature f = ProtocolUtils.getSubWellFeatureByName(fName, pClass);
				if (f == null) {
					EclipseLog.warn(String.format("Feature mapping failure: %s in %s", fName, pClass), Activator.PLUGIN_ID);
				} else {
					featureMapping.put(fName, f);
				}
			}
			return null;
		});
		
		// To conserve memory, process the data in groups of 50.
		int groupNr = 1;
		int groupSize = 50;
		
		Map<SubWellFeature, Map<Well, Object>> dataToSave = new HashMap<>();
		for (String featureName: featureNames) {
			SubWellFeature feature = featureMapping.get(featureName);
			if (feature == null) continue;
			
			Map<Well, Object> data = new HashMap<>();
			
			for (String wellId: wellIds) {
				final Well well = PlateUtils.getWell(plate, Integer.parseInt(wellId));
				if (well.getStatus() == WellStatus.REJECTED_DATACAPTURE.getCode()) continue;
				
				String key = String.format("%s%s.%s", DefaultDataCaptureStore.WELL_SWDATA_PREFIX, wellId, featureName);
				Object value = store.readValue(key);
				data.put(well, value);
			}
			
			if (!data.isEmpty()) dataToSave.put(feature, data);
			
			if (groupNr % groupSize == 0) processDataGroup(dataToSave);
			groupNr++;
		}
		
		// Process the remaining data, if any.
		processDataGroup(dataToSave);
	}

	private void processDataGroup(Map<SubWellFeature, Map<Well, Object>> dataToSave) throws IOException {
		if (dataToSave.isEmpty()) return;
		hasSubwellData = true;
		SubWellService.getInstance().updateData(dataToSave);
		dataToSave.clear();
	}
	
	@Override
	public void postPersist(Plate plate) throws DataCaptureException, IOException {
		if (hasSubwellData) {
			plate.setSubWellDataAvailable(true);
			
			// If needed, trigger a subwell data calculation.
			boolean triggerSubwellCalculation = ProtocolUtils.getFeatures(plate).stream()
					.anyMatch(f -> f.isCalculated() && CalculationTrigger.SubwellDataChange.toString().equals(f.getCalculationTrigger()));
			if (triggerSubwellCalculation) CalculationService.getInstance().triggerSubWellCalculation(plate);
		}
	}
}
