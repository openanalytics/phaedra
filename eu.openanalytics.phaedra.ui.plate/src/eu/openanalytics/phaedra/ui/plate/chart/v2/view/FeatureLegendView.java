package eu.openanalytics.phaedra.ui.plate.chart.v2.view;

import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend.ACTIONS;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend.GROUPING;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend.NAME;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend.NUMBER_AVAILABLE_POINTS;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend.NUMBER_SELECTED_POINTS;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend.NUMBER_VISIBLE_POINTS;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend.SELECTED_FEATURES;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegendItem.OPACITY;
import static eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegendItem.SIZE;

import java.util.List;
import java.util.Observer;

import org.eclipse.core.runtime.PlatformObject;
import org.eclipse.jface.viewers.CellEditor;
import org.eclipse.jface.viewers.EditingSupport;
import org.eclipse.jface.viewers.TreeViewerColumn;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;

import eu.openanalytics.phaedra.base.ui.charting.v2.chart.AbstractLegend;
import eu.openanalytics.phaedra.base.ui.charting.v2.data.IDataProvider;
import eu.openanalytics.phaedra.base.ui.charting.v2.grouping.IGroupingStrategy;
import eu.openanalytics.phaedra.base.ui.charting.v2.layer.AbstractChartLayer;
import eu.openanalytics.phaedra.base.ui.charting.v2.view.BaseLegendView;
import eu.openanalytics.phaedra.base.ui.util.misc.CustomComboBoxCellEditor;
import eu.openanalytics.phaedra.model.plate.util.PlateUtils;
import eu.openanalytics.phaedra.model.protocol.vo.ProtocolClass;
import eu.openanalytics.phaedra.ui.plate.chart.v2.grouping.AbstractAnnotationGroupingStrategy;
import eu.openanalytics.phaedra.ui.plate.chart.v2.grouping.AbstractClassificationGroupingStrategy;
import eu.openanalytics.phaedra.ui.plate.chart.v2.grouping.AbstractFeatureGroupingStrategy;

public class FeatureLegendView<ENTITY, ITEM> extends BaseLegendView<ENTITY, ITEM> {

	public static final String CLASSIFICATION = "Classification";
	public static final String ANNOTATION = "Annotation";
	

	private String[] COLUMNS = new String[] { NAME, SIZE, OPACITY, GROUPING, "Custom",
			NUMBER_AVAILABLE_POINTS, NUMBER_SELECTED_POINTS, NUMBER_VISIBLE_POINTS, SELECTED_FEATURES, ACTIONS };
	
	private CustomComboBoxCellEditor customCellEditor;
	private ProtocolClass pClass;
	private AbstractFeatureGroupingStrategy<ENTITY, ITEM, ?> strategy;

	public FeatureLegendView(Composite parent, List<AbstractChartLayer<ENTITY, ITEM>> chartLayers,
			List<IGroupingStrategy<ENTITY, ITEM>> groupingStrategies) {

		super(parent, chartLayers, groupingStrategies);
	}

	@SuppressWarnings("unchecked")
	@Override
	public void addSpecificColumns() {
		customCellEditor = new CustomComboBoxCellEditor(getLegendViewer().getTree(), new String[] { "" });

		// Classification column, only visible when grouping by classification
		final TreeViewerColumn customCol = new TreeViewerColumn(getLegendViewer(), SWT.LEFT);
		customCol.getColumn().setWidth(0);
		customCol.getColumn().setResizable(false);

		getLayerGroupingChangedObservable().addObserver((observable, arg) -> {
			AbstractChartLayer<ENTITY, ITEM> layer = (AbstractChartLayer<ENTITY, ITEM>) arg;
			IDataProvider<ENTITY, ITEM> dataProvider = layer.getDataProvider();
			if (dataProvider.getActiveGroupingStrategy() instanceof AbstractClassificationGroupingStrategy) {
				strategy = (AbstractClassificationGroupingStrategy<ENTITY, ITEM, ?>) dataProvider.getActiveGroupingStrategy();
				customCol.getColumn().setWidth(100);
				customCol.getColumn().setResizable(true);
				customCol.getColumn().setText(CLASSIFICATION);
				customCol.setEditingSupport(getCustomEditingSupport());
				customCellEditor.setItems(((AbstractClassificationGroupingStrategy) strategy).getClassificationLabels(dataProvider));
			} else if (dataProvider.getActiveGroupingStrategy() instanceof AbstractAnnotationGroupingStrategy) {
				strategy = (AbstractAnnotationGroupingStrategy<ENTITY, ITEM, ?>) dataProvider.getActiveGroupingStrategy();
				customCol.getColumn().setWidth(100);
				customCol.getColumn().setResizable(true);
				customCol.getColumn().setText(ANNOTATION);
				customCol.setEditingSupport(getCustomEditingSupport());
				customCellEditor.setItems(((AbstractAnnotationGroupingStrategy) strategy).getAnnotationLabels(dataProvider));
			} else {
				strategy = null;
				customCol.getColumn().setWidth(0);
				customCol.getColumn().setResizable(false);
			}
		});
	}

	private EditingSupport getCustomEditingSupport() {
		return new EditingSupport(getLegendViewer()) {
			@SuppressWarnings("unchecked")
			@Override
			protected void setValue(Object element, Object value) {
				if (strategy == null) return;
				if (!(element instanceof AbstractLegend) || value == null) return;
				String[] items = customCellEditor.getItems();
				Integer index = Integer.valueOf(String.valueOf(value));
				if (items.length == 0 || index < 0 || index >= items.length) return;
				String f = items[index];
				AbstractLegend<ENTITY, ITEM> legend = (AbstractLegend<ENTITY, ITEM>) element;
				if (strategy instanceof AbstractClassificationGroupingStrategy)
					((AbstractClassificationGroupingStrategy)strategy).setSelectedFeature(f, legend.getDataProvider());
				else if (strategy instanceof AbstractAnnotationGroupingStrategy)
					((AbstractAnnotationGroupingStrategy)strategy).setSelectedFeature(f, legend.getDataProvider());
				getLayerGroupingChangedObservable().valueChanged(legend.getLayer());
			}

			@Override
			protected Object getValue(Object element) {
				if (strategy == null) return null;
				if (!(element instanceof AbstractLegend)) return null;
				String selectedFeature = strategy.getSelectedFeature();
				String[] currentItems = customCellEditor.getItems();
				for (int i = 0; i < currentItems.length; i++) {
					if (currentItems[i].equals(selectedFeature)) return i;
				}
				return 0;
			}

			@Override
			protected CellEditor getCellEditor(Object element) {
				return customCellEditor;
			}

			@Override
			protected boolean canEdit(Object element) {
				if (element instanceof AbstractLegend) {
					AbstractLegend<?, ?> legend = (AbstractLegend<?, ?>) element;
					if (legend.getDataProvider().getActiveGroupingStrategy() instanceof AbstractFeatureGroupingStrategy)
						return true;
				}
				return false;
			}
		};
	}

	@Override
	public String getColumnName(int columnIndex) {
		return COLUMNS[columnIndex];
	}

	public Observer getItemSelectionChangedObservable() {
		return (o, arg) -> {
			if (strategy == null) return;
			if (!(arg instanceof List)) return;
			List<?> list = (List<?>) arg;
			if (list.isEmpty()) return;
			Object object = list.get(0);
			if (!(object instanceof PlatformObject)) return;
			ProtocolClass newPClass = PlateUtils.getProtocolClass((PlatformObject) object);
			if (newPClass.equals(pClass)) return;
			if (strategy instanceof AbstractClassificationGroupingStrategy) {
				AbstractClassificationGroupingStrategy<ENTITY,ITEM,?> classificationStrategy = (AbstractClassificationGroupingStrategy) strategy;
				strategy.setSelectedFeature(null);
				for (AbstractChartLayer<ENTITY, ITEM> layer : getChartLayers()) {
					if (!layer.isDataLayer()) continue;
					if (layer.getDataProvider().getActiveGroupingStrategy() == strategy) {
						customCellEditor.setItems(classificationStrategy.getClassificationLabels(layer.getDataProvider()));
					}
				}	
			} else if (strategy instanceof AbstractAnnotationGroupingStrategy) {
				AbstractAnnotationGroupingStrategy<ENTITY,ITEM,?> annotationStrategy = (AbstractAnnotationGroupingStrategy) strategy;
				strategy.setSelectedFeature(null);
				for (AbstractChartLayer<ENTITY, ITEM> layer : getChartLayers()) {
					if (!layer.isDataLayer()) continue;
					if (layer.getDataProvider().getActiveGroupingStrategy() == strategy) {
						customCellEditor.setItems(annotationStrategy.getAnnotationLabels(layer.getDataProvider()));
					}
				}	
			}
			
		};
	}

}