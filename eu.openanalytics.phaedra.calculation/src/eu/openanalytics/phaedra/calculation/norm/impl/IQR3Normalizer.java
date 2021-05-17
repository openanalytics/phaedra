package eu.openanalytics.phaedra.calculation.norm.impl;

import eu.openanalytics.phaedra.calculation.norm.NormalizationKey;
import eu.openanalytics.phaedra.calculation.norm.NormalizationUtils;

public class IQR3Normalizer extends BaseNormalizer {
	
	@Override
	public String getId() {
		return "IQR3";
	}

	@Override
	protected double[] calculateControls(NormalizationKey key) {
		double median = NormalizationUtils.getSamplesStat("median", key);
		double quartile3 = NormalizationUtils.getSamplesStat("quartile3", key);
		return new double[] { median, quartile3 };
	}

	@Override
	protected double normalizeValue(double rawValue, double[] controls) {
		return ( rawValue - controls[0] ) / ( controls[1] - controls[0] );
	}
	
}
