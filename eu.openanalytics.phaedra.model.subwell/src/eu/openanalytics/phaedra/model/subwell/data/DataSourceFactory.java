package eu.openanalytics.phaedra.model.subwell.data;

public class DataSourceFactory {

	public static ISubWellDataSource loadDataSource(String dsType) {
		if ("db".equalsIgnoreCase(dsType)) {
			return new DBDataSource();
		} else if ("hdf5".equalsIgnoreCase(dsType)) {
			return new HDF5Datasource();
		} else if ("s3".equalsIgnoreCase(dsType)) {
			return new S3DataSource();
		} else {
			throw new RuntimeException("Unknown datasource type: " + dsType);
		}
	}
}
