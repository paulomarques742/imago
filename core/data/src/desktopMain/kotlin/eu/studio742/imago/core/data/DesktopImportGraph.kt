package eu.studio742.imago.core.data

/** The importer of this computer's imports, on the graph's own server client. */
fun DesktopDataGraph.mediaImporter(): MediaImporter = MediaImporter(configuration, api)

/** The background reading that marks what the server already has, while the person chooses. */
fun DesktopDataGraph.importScanner(): ImportScanner = ImportScanner(configuration, api)
