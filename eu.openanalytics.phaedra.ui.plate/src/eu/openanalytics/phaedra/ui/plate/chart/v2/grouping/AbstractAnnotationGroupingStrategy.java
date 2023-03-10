package eu.openanalytics.phaedra.ui.plate.chart.v2.grouping;

import java.util.BitSet;
import java.util.List;
import java.util.Map.Entry;

import eu.openanalytics.phaedra.base.ui.charting.v2.data.IDataProvider;
import eu.openanalytics.phaedra.base.util.CollectionUtils;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
import eu.openanalytics.phaedra.model.protocol.vo.IFeature;
import uk.ac.starlink.topcat.BitsRowSubset;

public abstract class AbstractAnnotationGroupingStrategy<ENTITY, ITEM, FEATURE extends IFeature>
extends AbstractFeatureGroupingStrategy<ENTITY, ITEM, FEATURE> {
	
	public AbstractAnnotationGroupingStrategy() {
		super();
	}
	
	@Override
	public String getName() {
		return "Group by annotation";
	}
	
	@Override
	public final BitsRowSubset[] groupData(IDataProvider<ENTITY, ITEM> dataProvider) {
		getGroups().clear();

		int rowCount = dataProvider.getTotalRowCount();
		if (rowCount == 0) {
			return new BitsRowSubset[] { new BitsRowSubset(UNMATCHED, new BitSet()) };
		}

		if (selectedFeature == null) {
			List<FEATURE> features = getAnnotationFeatures(dataProvider);
			if (!features.isEmpty()) selectedFeature = features.get(0);
		}

		if (selectedFeature == null) {
			// No classification feature found: put everything in one group.
			BitSet bitSet = new BitSet();
			bitSet.set(0, rowCount, true);
			getGroups().put(UNMATCHED, bitSet);
		} else {
			performGrouping(selectedFeature, dataProvider, rowCount);
		}

		BitsRowSubset[] subsets = new BitsRowSubset[getGroupCount()];
		int subsetsIterator = 0;
		for (Entry<String, BitSet> entry : getGroups().entrySet()) {
			subsets[subsetsIterator++] = new BitsRowSubset(entry.getKey(), entry.getValue());
		}

		return subsets;
	}

	protected abstract List<FEATURE> getAnnotationFeatures(IDataProvider<ENTITY, ITEM> dataProvider);

	public String[] getAnnotationLabels(IDataProvider<ENTITY, ITEM> dataProvider) {
		List<FEATURE> annotationFeatures = getAnnotationFeatures(dataProvider);
		return CollectionUtils.transformToStringArray(annotationFeatures, ProtocolUtils.FEATURE_NAMES);
	}
	
	public void setSelectedFeature(String annotationLabel, IDataProvider<ENTITY, ITEM> dataProvider) {
		List<FEATURE> features = getAnnotationFeatures(dataProvider);
		for (FEATURE f : features) {
			if (f.getName().equals(annotationLabel)) {
				selectedFeature = f;
				return;
			}
		}
	}
}
