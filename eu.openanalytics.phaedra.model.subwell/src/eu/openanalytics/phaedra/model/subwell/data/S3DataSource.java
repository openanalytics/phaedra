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
import eu.openanalytics.phaedra.model.protocol.ProtocolService;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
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
	public void preloadData(List<Well> wells, List<SubWellFeature> features, SubWellDataCache cache, IProgressMonitor monitor) {
		List<Plate> plates = new ArrayList<Well>(wells).stream().map(Well::getPlate).distinct().collect(Collectors.toList());
		for (Plate plate: plates) {
			long measId = plate.getId();
			features.parallelStream().forEach(f -> {
				String column = f.getName();
				try {
					boolean fullyCached = wells.stream().allMatch(well -> cache.isCached(well, f));
					if (fullyCached) return;
					
					Map<Integer, float[]> data = dao.readMultiWellArray(measId, column);
					
					for (Well well: plate.getWells()) {
						int wellNr = PlateUtils.getWellNr(well);
						float[] dataForWell = data.get(wellNr);
						cache.putData(well, f, dataForWell);
					}
				} catch (IOException e) {
					throw new RuntimeException(
							String.format("Failed to retrieve subwell data for measurement %d, column %s", measId, column), e);
				}
			});	
		}
	}


	@Override
	public void updateData(Map<SubWellFeature, Map<Well, Object>> data) {
		long plateCount = data.values().stream().flatMap(m -> m.keySet().stream()).map(w -> w.getPlate()).distinct().count();
		if (plateCount > 1) throw new IllegalArgumentException("Cannot update subwell data for multiple plates at once");

		data.keySet().parallelStream().forEach(f -> {
			long measId = 0;
			String column = f.getName();

			try {
				// Start off the existing data, updating it where needed.
				Map<Integer, float[]> dataMap = dao.readMultiWellArray(measId, column);
				
				for (Well well: data.get(f).keySet()) {
					measId = well.getPlate().getId();
					int wellNr = PlateUtils.getWellNr(well);
					float[] dataForWell = (float[]) data.get(f).get(well);
					dataMap.put(wellNr, dataForWell);
				}
			
				dao.writeMultiWellArray(measId, column, dataMap);
			} catch (IOException e) {
				throw new RuntimeException(
						String.format("Failed to write subwell data for measurement %d, column %s", measId, column), e);
			}
		});
	}

	@Override
	public void cloneData(Plate from, Plate to) {
		ProtocolClass pClass = ProtocolUtils.getProtocolClass(from);
		List<SubWellFeature> features = ProtocolService.streamableList(pClass.getSubWellFeatures());
		features.parallelStream().forEach(f -> {
			try {
				dao.copyObject(from.getId(), to.getId(), f.getName());
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		});
	}
	
	@Override
	public void close() {
		dao.close();
	}

}
