package service;

/**
 * Query for listTasks. All fields are optional, which is a good fit for
 * the Builder pattern.
 */
public final class TaskQuery {
    private final String completed;   // "true" / "false"
    private final String priority;    // LOW / MEDIUM / HIGH
    private final String dueBefore;   // ISO date, inclusive
    private final String search;      // substring match on title + description
    private final String sortBy;      // createdAt (default) / dueDate / priority / title
    private final String order;       // asc (default) / desc
    private final Integer page;       // 0-based, default 0
    private final Integer size;       // default 20

    private TaskQuery(Builder b) {
        this.completed = b.completed;
        this.priority = b.priority;
        this.dueBefore = b.dueBefore;
        this.search = b.search;
        this.sortBy = b.sortBy;
        this.order = b.order;
        this.page = b.page;
        this.size = b.size;
    }

    public String getCompleted() { return completed; }
    public String getPriority() { return priority; }
    public String getDueBefore() { return dueBefore; }
    public String getSearch() { return search; }
    public String getSortBy() { return sortBy; }
    public String getOrder() { return order; }
    public Integer getPage() { return page; }
    public Integer getSize() { return size; }

    public static final class Builder {
        private String completed;
        private String priority;
        private String dueBefore;
        private String search;
        private String sortBy;
        private String order;
        private Integer page;
        private Integer size;

        public Builder completed(String v) { this.completed = v; return this; }
        public Builder priority(String v) { this.priority = v; return this; }
        public Builder dueBefore(String v) { this.dueBefore = v; return this; }
        public Builder search(String v) { this.search = v; return this; }
        public Builder sortBy(String v) { this.sortBy = v; return this; }
        public Builder order(String v) { this.order = v; return this; }
        public Builder page(Integer v) { this.page = v; return this; }
        public Builder size(Integer v) { this.size = v; return this; }

        public TaskQuery build() { return new TaskQuery(this); }
    }
}
