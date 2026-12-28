package dev.hireflow;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RecruitingRepository {
    private final JdbcClient jdbc;
    RecruitingRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    int health() { return jdbc.sql("SELECT 1").query(Integer.class).single(); }

    List<Map<String, Object>> jobs(int page, String filter) {
        return jdbc.sql("""
                SELECT id, title, description, state FROM jobs
                WHERE organization_id=1 AND title ILIKE :filter ESCAPE ''
                ORDER BY id DESC LIMIT 20 OFFSET :offset
                """).param("filter", "%" + filter + "%").param("offset", page * 20).query().listOfRows();
    }

    long addJob(String title, String description) {
        return jdbc.sql("""
                INSERT INTO jobs(organization_id,title,description,state) VALUES (1,:title,:description,'OPEN')
                RETURNING id
                """).param("title", title).param("description", description).query(Long.class).single();
    }

    boolean changeJobState(long jobId, String expected, String target) {
        return jdbc.sql("""
                UPDATE jobs SET state=:target
                WHERE organization_id=1 AND id=:id AND state=:expected
                """).param("target", target).param("id", jobId).param("expected", expected).update() == 1;
    }

    boolean hasJob(long jobId) {
        return jdbc.sql("SELECT EXISTS(SELECT 1 FROM jobs WHERE organization_id=1 AND id=:id)")
                .param("id", jobId).query(Boolean.class).single();
    }

    List<Map<String, Object>> candidates(int page, String filter) {
        return jdbc.sql("""
                SELECT id, full_name, email FROM candidates
                WHERE organization_id=1 AND full_name ILIKE :filter ESCAPE ''
                ORDER BY id DESC LIMIT 20 OFFSET :offset
                """).param("filter", "%" + filter + "%").param("offset", page * 20).query().listOfRows();
    }

    long addCandidate(String name, String email) {
        return jdbc.sql("""
                INSERT INTO candidates(organization_id,full_name,email) VALUES (1,:name,:email) RETURNING id
                """).param("name", name).param("email", email).query(Long.class).single();
    }

    List<Map<String, Object>> applications(int page, String stage) {
        return jdbc.sql("""
                SELECT a.id, j.title, c.full_name, a.stage, a.version FROM applications a
                JOIN jobs j ON j.id=a.job_id JOIN candidates c ON c.id=a.candidate_id
                WHERE a.organization_id=1 AND (:stage='' OR a.stage=:stage)
                ORDER BY a.id DESC LIMIT 20 OFFSET :offset
                """).param("stage", stage).param("offset", page * 20).query().listOfRows();
    }

    Optional<Long> addApplication(long job, long candidate) {
        return jdbc.sql("""
                WITH open_job AS MATERIALIZED (
                    SELECT id FROM jobs WHERE organization_id=1 AND id=:job AND state='OPEN'
                    FOR SHARE
                )
                INSERT INTO applications(organization_id,job_id,candidate_id)
                SELECT 1,j.id,c.id FROM open_job j CROSS JOIN candidates c
                WHERE c.organization_id=1 AND c.id=:candidate
                RETURNING id
                """).param("job", job).param("candidate", candidate).query(Long.class).optional();
    }

    Optional<String> stage(long id) {
        return jdbc.sql("SELECT stage FROM applications WHERE organization_id=1 AND id=:id")
                .param("id", id).query(String.class).optional();
    }

    int move(long id, long version, String before, String after) {
        return jdbc.sql("""
                UPDATE applications SET stage=:after,version=version+1
                WHERE organization_id=1 AND id=:id AND version=:version AND stage=:before
                """).param("id", id).param("version", version).param("before", before).param("after", after).update();
    }

    void recordStage(long id, String before, String after) {
        jdbc.sql("INSERT INTO stage_history(application_id,previous_stage,next_stage) VALUES(:id,:before,:after)")
                .param("id", id).param("before", before).param("after", after).update();
    }

    List<Map<String, Object>> history(long id) {
        return jdbc.sql("""
                SELECT h.previous_stage,h.next_stage,h.changed_at FROM stage_history h
                JOIN applications a ON h.application_id=a.id WHERE a.organization_id=1 AND a.id=:id
                ORDER BY h.id DESC LIMIT 100
                """).param("id", id).query().listOfRows();
    }

    List<Map<String, Object>> metrics() {
        return jdbc.sql("SELECT stage, count(*) AS total FROM applications WHERE organization_id=1 GROUP BY stage")
                .query().listOfRows();
    }
}
