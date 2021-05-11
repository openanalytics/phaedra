package eu.openanalytics.phaedra.calculation.norm.impl;

import eu.openanalytics.phaedra.calculation.norm.NormalizationKey;
import eu.openanalytics.phaedra.calculation.norm.NormalizationUtils;

public class IQR1Normalizer extends BaseNormalizer {

	@Override
	public String getId() {
		return "IQR1";
	}

	@Override
	protected double[] calculateControls(NormalizationKey key) {
		double median = NormalizationUtils.getSamplesStat("median", key);
		double quartile1 = NormalizationUtils.getSamplesStat("quartile1", key);
		return new double[] { median, quartile1 };
	}

	@Override
	protected double normalizeValue(double rawValue, double[] controls) {
		return ( rawValue - controls[0] ) / ( controls[0] - controls[1] );
	}

}
