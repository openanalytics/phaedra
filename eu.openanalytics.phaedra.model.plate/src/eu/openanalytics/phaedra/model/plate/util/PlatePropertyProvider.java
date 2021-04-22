package eu.openanalytics.phaedra.model.plate.util;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import eu.openanalytics.phaedra.base.environment.Screening;
import eu.openanalytics.phaedra.base.util.io.FileUtils;
import eu.openanalytics.phaedra.model.plate.PlateService;
import eu.openanalytics.phaedra.model.plate.vo.Plate;
import eu.openanalytics.phaedra.model.protocol.property.ObjectPropertyService;

public class PlatePropertyProvider {

	private static final String SEQUENCE = "Sequence";
	private static final String BARCODE = "Barcode";
	private static final String DESCRIPTION = "Description";
	private static final String LINK_INFO = "Link Info";
	private static final String CALCULATION = "Calculation";
	private static final String EXPERIMENT = "Experiment";
	private static final String PROTOCOL = "Protocol";
	private static final String PROTOCOL_CLASS = "Protocol Class";
	private static final String SIZE_SUBWELL_DATA = "Size Subwell Data";
	private static final String SIZE_IMAGE_DATA = "Size Image Data";
	private static final String SUBWELL_DATA_FILE = "Subwell Data File";
	public static final String PLATE_SOURCE_FILE = "Plate Source File";

	public static String[] getKeys(Plate p) {
		List<String> keys = new ArrayList<>();
		if (p != null) {
			keys.add(SEQUENCE);
			keys.add(BARCODE);
			keys.add(DESCRIPTION);
			keys.add(LINK_INFO);
			keys.add(CALCULATION);
			keys.add(EXPERIMENT);
			keys.add(PROTOCOL);
			keys.add(PROTOCOL_CLASS);
			keys.add(SIZE_SUBWELL_DATA);
			keys.add(SIZE_IMAGE_DATA);
			keys.add(SUBWELL_DATA_FILE);
			keys.add(PLATE_SOURCE_FILE);

			Map<String,String> props = PlateService.getInstance().getPlateProperties(p);
			for (String prop : props.keySet()) {
				if (!prop.isEmpty()) keys.add(prop);
			}
		}

		String[] keyArray = keys.toArray(new String[keys.size()]);
		Arrays.sort(keyArray);
		return keyArray;

	}

	public static String getValue(String key, Plate p) {
		switch(key) {
		case SEQUENCE: return "" + p.getSequence();
		case BARCODE: return p.getBarcode();
		case DESCRIPTION: return p.getDescription() == null ? "" : p.getDescription();
		case LINK_INFO: return p.getInfo() == null ? "" : p.getInfo();
		case CALCULATION: return p.getCalculationDate() == null ? "" : p.getCalculationDate().toString();
		case EXPERIMENT: return p.getExperiment().toString();
		case PROTOCOL: return p.getExperiment().getProtocol().toString();
		case PROTOCOL_CLASS: return PlateUtils.getProtocolClass(p).toString();
		case SIZE_SUBWELL_DATA:
			String hdf5Path = PlateService.getInstance().getPlateFSPath(p);
			return getFileSize(hdf5Path + "/" + p.getId() + ".h5");
		case SIZE_IMAGE_DATA:
			String imgPath = PlateService.getInstance().getImageFSPath(p);
			return getFileSize(imgPath);
		case SUBWELL_DATA_FILE:
			String path = PlateService.getInstance().getPlateFSPath(p) + "/" + p.getId() + ".h5";
			return path.replace('/', '\\');
		case PLATE_SOURCE_FILE:
			String sourceFile = ObjectPropertyService.getInstance().getStringValue(Plate.class.getName(), p.getId(), PLATE_SOURCE_FILE);
			return sourceFile;
		default:
			Map<String,String> props = PlateService.getInstance().getPlateProperties(p);
			return props.get(key);
		}
	}

	private static String getFileSize(String fileName) {
		if (fileName != null) {
			try {
				long length = Screening.getEnvironment().getFileServer().getLength(fileName);
				return FileUtils.getHumanReadableByteCount(length, false);
			} catch (IOException e) {}
		}
		return "";
	}

}
