package eu.openanalytics.phaedra.ui.plate.chart.v2.grouping;

import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import eu.openanalytics.phaedra.base.ui.charting.v2.data.IDataProvider;
import eu.openanalytics.phaedra.model.plate.PlateService;
import eu.openanalytics.phaedra.model.plate.util.PlateUtils;
import eu.openanalytics.phaedra.model.plate.vo.FeatureValue;
import eu.openanalytics.phaedra.model.plate.vo.Plate;
import eu.openanalytics.phaedra.model.plate.vo.Well;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
import eu.openanalytics.phaedra.model.protocol.vo.Feature;
import eu.openanalytics.phaedra.model.protocol.vo.ProtocolClass;

public class AnnotationGroupingStrategy extends AbstractAnnotationGroupingStrategy<Plate, Well, Feature> {

	@Override
	protected void performGrouping(Feature feature, IDataProvider<Plate, Well> dataProvider, int rowCount) {
		int size = 0;
		for (Well w : dataProvider.getCurrentItems()) {
			if (dataProvider.getCurrentFilter().get(size)) {
				List<FeatureValue> fValues = PlateService.getInstance().getWellData(w, Collections.singletonList(feature));

				String lbl = UNMATCHED;
				if (fValues != null && !fValues.isEmpty()) {
					lbl = fValues.get(0).getRawStringValue();
				}

				getGroups().putIfAbsent(lbl, new BitSet(rowCount));
				getGroups().get(lbl).set(size, true);
			}
			size++;
		}
	}

	@Override
	protected List<Feature> getAnnotationFeatures(IDataProvider<Plate, Well> dataProvider) {
		Plate plate = dataProvider.getCurrentEntities().get(0);
		ProtocolClass pClass = PlateUtils.getProtocolClass(plate);
		List<Feature> result = ProtocolUtils.getFeatures(pClass).stream()
				.filter(feature -> feature.isAnnotation() == true)
				.collect(Collectors.toList());
		return result;
	}
}
