package in.govassist.dao;

import in.govassist.model.AttributeSpec;
import in.govassist.model.Scheme;
import java.util.List;

/** Read-only: scheme rules and the questions that feed them. */
public interface SchemeDao {
    List<Scheme> findAll();

    /** Every question any scheme reads, in order of first use. */
    List<AttributeSpec> attributes();
}
