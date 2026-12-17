package app.obsilearn

import app.obsilearn.ui.nameOf
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceNameTest {
    @Test fun theLastFolderNamesIt() {
        assertEquals("DAV Test Course", nameOf("http://10.0.2.2:8791/DAV%20Test%20Course/"))
        assertEquals("Courses", nameOf("https://nas.local:5006/home/Courses"))
        assertEquals("C++ notes", nameOf("http://nas/C++%20notes/"))
    }

    @Test fun noFolderGivesTheServerNotAPort() {
        assertEquals("Shared folder", nameOf("http://10.0.2.2:8791/"))
        assertEquals("nas.local", nameOf("http://user@nas.local:5005"))
    }
}
