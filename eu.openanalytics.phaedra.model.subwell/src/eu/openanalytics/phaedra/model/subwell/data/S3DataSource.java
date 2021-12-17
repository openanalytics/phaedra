package eu.openanalytics.phaedra.model.subwell.data;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.eclipse.core.runtime.IProgressMonitor;

import eu.openanalytics.phaedra.model.plate.util.PlateUtils;
import eu.openanalytics.phaedra.model.plate.vo.Plate;
import eu.openanalytics.phaedra.model.plate.vo.Well;
import eu.openanalytics.phaedra.model.protocol.vo.ProtocolClass;
import eu.openanalytics.phaedra.model.protocol.vo.SubWellFeature;
import eu.openanalytics.phaedra.model.subwell.cache.SubWellDataCache;

/**
 * Note: the plateId is used as the measId.
 */
public class S3DataSource implements ISubWellDataSource {

	private S3DataSourceDAO dao;
	
	public S3DataSource() {
		dao = new S3DataSourceDAO();
		dao.init();
	}
	
	@Override
	public int getNrCells(Well well) {
		ProtocolClass pClass = PlateUtils.getProtocolClass(well);
		for (SubWellFeature feature : pClass.getSubWellFeatures()) {
			float[] data = getNumericData(well, feature);
			if (data != null) return data.length;
		}
		return 0;
	}

	@Override
	public float[] getNumericData(Well well, SubWellFeature feature) {
		long measId = well.getPlate().getId();
		String column = feature.getName();
		int wellNr = PlateUtils.getWellNr(well);
		try {
			return dao.readSingleWellArray(measId, column, wellNr);
		} catch (IOException e) {
			throw new RuntimeException(
					String.format("Failed to retrieve subwell data for measurement %d, well %d, column %s", measId, wellNr, column), e);
		}
	}

	@Override
	public String[] getStringData(Well well, SubWellFeature feature) {
		return null;
	}

	@Override
	public void updateData(Map<SubWellFeature, Map<Well, Object>> data) {
		throw new UnsupportedOperationException("updateData is not implemented for S3");
//		for (SubWellFeature feature: data.keySet()) {
//			Map<Well, Object> dataForFeature = data.get(feature);
//			for (Well well: dataForFeature.keySet()) {
//				Object dataToSave = dataForFeature.get(well);
//				if (dataToSave == null) continue;
//				
//				long measId = well.getPlate().getId();
//				String key = makeKey(well, feature);
//				try {
//					dao.putMeasObject(measId, key, dataToSave);
//				} catch (IOException e) {
//					throw new RuntimeException(
//							String.format("Failed to store subwell data for measurement %d, key %s", measId, key), e);
//				}
//			}
//		}
	}

	@Override
	public void cloneData(Plate from, Plate to) {
		throw new UnsupportedOperationException("updateData is not implemented for S3");
//		try {
//			String[] keys = dao.listMeasObjects(from.getId(), PREFIX_SW_DATA);
//			for (String key: keys) {
//				Object data = dao.getMeasObject(from.getId(), key);
//				dao.putMeasObject(to.getId(), key, data);
//			}
//		} catch (IOException e) {
//			throw new RuntimeException(
//					String.format("Failed to clone subwell data from measurement %d", from.getId()), e);
//		}
	}

	@Override
	public void preloadData(List<Well> wells, List<SubWellFeature> features, SubWellDataCache cache, IProgressMonitor monitor) {
		List<Plate> plates = new ArrayList<Well>(wells).stream().map(Well::getPlate).distinct().collect(Collectors.toList());
		for (Plate plate: plates) {
			long measId = plate.getId();
			features.parallelStream().forEach(f -> {
				String column = f.getName();
				try {
					dao.readMultiWellArray(measId, column);
				} catch (IOException e) {
					throw new RuntimeException(
							String.format("Failed to retrieve subwell data for measurement %d, column %s", measId, column), e);
				}
			});	
		}
//		Set<Pair<Well, SubWellFeature>> pairs = new HashSet<>();
//		for (Well well: wells) {
//			for (SubWellFeature feature: features) {
//				pairs.add(Pair.of(well, feature));
//			}
//		}
//		pairs.parallelStream().forEach(pair -> {
//			float[] data = getNumericData(pair.getKey(), pair.getValue());
//			cache.putData(pair.getKey(), pair.getValue(), data);
//		});
	}

	@Override
	public void close() {
		dao.close();
	}

}
