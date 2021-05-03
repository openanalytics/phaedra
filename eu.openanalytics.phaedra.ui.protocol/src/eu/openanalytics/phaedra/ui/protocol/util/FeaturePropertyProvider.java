package eu.openanalytics.phaedra.ui.protocol.util;

import org.apache.commons.lang3.StringUtils;

import eu.openanalytics.phaedra.model.curve.CurveFitService;
import eu.openanalytics.phaedra.model.curve.CurveFitSettings;
import eu.openanalytics.phaedra.model.protocol.vo.Feature;

public class FeaturePropertyProvider {
	
	private static final String F_NAME = "Name";
	private static final String F_ID = "Id";
	private static final String F_PROTOCOL_CLASS = "Protocol Class";
	private static final String F_POS_CONTROL = "Positive Control";
	private static final String F_NEG_CONTROL = "Negative Control";
	private static final String F_IS_KEY = "Key?";
	private static final String F_IS_NUMERIC = "Numeric?";
	private static final String F_CURVE = "Curve?";
	
	private static final String YES = "Yes";
	private static final String NO = "No";
	private static final String NONE = "None";

	public static String[] getKeys() {
		return new String[] {F_NAME, F_ID, F_PROTOCOL_CLASS, F_POS_CONTROL, F_NEG_CONTROL, F_IS_KEY, F_IS_NUMERIC, F_CURVE};
	}
	
	public static String getValue(String key, Feature f) {
		switch(key) {
		case F_NAME: return f.getName();
		case F_ID: return "" + f.getId();
		case F_PROTOCOL_CLASS: return f.getProtocolClass().getName();
		case F_IS_KEY: return f.isKey() ? YES: NO;
		case F_IS_NUMERIC: return f.isNumeric() ? YES: NO;
		case F_CURVE: {
			CurveFitSettings settings = CurveFitService.getInstance().getSettings(f);
			if (settings == null) return NONE;
			return settings.getModelId();
		}
		case F_POS_CONTROL: return StringUtils.isNotBlank(f.getHighWellTypeCode()) ? f.getHighWellTypeCode() : f.getProtocolClass().getHighWellTypeCode();
		case F_NEG_CONTROL: return StringUtils.isNotBlank(f.getLowWellTypeCode()) ? f.getLowWellTypeCode() : f.getProtocolClass().getLowWellTypeCode();
		default: return StringUtils.EMPTY;
		}
	}
}
