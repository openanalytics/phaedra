package eu.openanalytics.phaedra.ui.plate.chart.v2.grouping;

import eu.openanalytics.phaedra.base.ui.charting.v2.data.IDataProvider;
import eu.openanalytics.phaedra.base.ui.charting.v2.grouping.DefaultGroupingStrategy;
import eu.openanalytics.phaedra.model.protocol.vo.IFeature;

public abstract class AbstractFeatureGroupingStrategy<ENTITY, ITEM, FEATURE extends IFeature>
extends DefaultGroupingStrategy<ENTITY, ITEM> {

	protected static final String UNMATCHED = "Unmatched";
	protected FEATURE selectedFeature;

	public AbstractFeatureGroupingStrategy() {
		super();
	}

	protected abstract void performGrouping(FEATURE feature, IDataProvider<ENTITY, ITEM> dataProvider, int rowCount);
	
	public String getSelectedFeature() {
		if (selectedFeature == null) return "";
		return selectedFeature.getName();
	}

	public void setSelectedFeature(FEATURE annotationFeature) {
		this.selectedFeature = annotationFeature;
	}
}