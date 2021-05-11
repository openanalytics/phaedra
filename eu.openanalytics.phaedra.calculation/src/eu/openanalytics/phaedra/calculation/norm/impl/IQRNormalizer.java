package eu.openanalytics.phaedra.calculation.norm.impl;

import eu.openanalytics.phaedra.calculation.norm.NormalizationKey;
import eu.openanalytics.phaedra.calculation.norm.NormalizationUtils;

public class IQRNormalizer extends BaseNormalizer {

	@Override
	public String getId() {
		return "IQR";
	}

	@Override
	protected double[] calculateControls(NormalizationKey key) {
		double median = NormalizationUtils.getSamplesStat("median", key);
		double quartile1 = NormalizationUtils.getSamplesStat("quartile1", key);
		double quartile3 = NormalizationUtils.getSamplesStat("quartile3", key);
		double iqr_s = quartile3 - quartile1;
		return new double[] { median, iqr_s };
	}

	@Override
	protected double normalizeValue(double rawValue, double[] controls) {
		return (rawValue - controls[0]) / controls[1];
	}

}
