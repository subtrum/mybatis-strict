package io.github.subtrum.mybatisstrict.mapper;

import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.wrapper.CountSelect;
import io.github.subtrum.mybatisstrict.wrapper.ExistsSelect;
import io.github.subtrum.mybatisstrict.wrapper.ExpectedUpdate;
import io.github.subtrum.mybatisstrict.wrapper.ListSelect;
import io.github.subtrum.mybatisstrict.wrapper.OneSelect;
import io.github.subtrum.mybatisstrict.wrapper.PageSelect;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Shared entity operations inherited by {@link IdMapper} and {@link PartitionMapper}. Business
 * mappers must not extend this interface directly. Every write requires a caller-managed
 * transaction.
 *
 * <p>Runtime contract failures (such as {@code RecordNotFoundException}, {@code
 * UnexpectedRowCountException}, {@code TooManyResultsException}, {@code StrictPersistenceException},
 * and {@code TransactionException}) are raised inside the MyBatis {@code Executor} interceptor;
 * native MyBatis wraps them in {@code PersistenceException} and Spring {@code SqlSessionTemplate}
 * wraps them in {@code MyBatisSystemException}. Inspect the {@code Throwable.getCause()} chain
 * rather than catching framework exception subclasses directly at the Mapper boundary.
 *
 * @param <E> the mapped {@code @DbTable} entity type
 */
public interface EntityMapper<E> {
    /**
     * Executes a single-row query, returning {@code null} when absent and raising
     * {@code TooManyResultsException} ({@code MS-R-0005}, wrapped in {@code PersistenceException} /
     * {@code MyBatisSystemException} in the cause chain) when multiple rows match.
     *
     * @param <R> projected or entity result type
     * @param query sealed single-row query
     * @return the matching record, or {@code null} if no row matches
     */
    @Nullable
    <R> R selectOneBy(@NotNull OneSelect<E, R> query);

    /**
     * Executes a required single-row query, raising {@code RecordNotFoundException} ({@code MS-R-0001})
     * when absent and {@code TooManyResultsException} ({@code MS-R-0005}) when multiple rows match
     * (wrapped in {@code PersistenceException} / {@code MyBatisSystemException} in the cause chain).
     *
     * @param <R> projected or entity result type
     * @param query sealed single-row query
     * @return the non-null matching record
     */
    @NotNull
    <R> R selectRequiredOneBy(@NotNull OneSelect<E, R> query);

    /**
     * Executes a bounded list query.
     *
     * @param <R> projected or entity result type
     * @param query sealed bounded list query
     * @return non-null list of matching records (empty if none match)
     */
    @NotNull
    <R> List<@NotNull R> selectListBy(@NotNull ListSelect<E, R> query);

    /**
     * Counts matching rows and fetches the requested page as separate queries.
     *
     * @param <R> projected or entity result type
     * @param query sealed paginated query
     * @return immutable {@link Page} containing matching records and total count
     */
    @NotNull
    <R> Page<R> selectPageBy(@NotNull PageSelect<E, R> query);

    /**
     * Checks whether at least one row matches the query predicates.
     *
     * @param query sealed existence query
     * @return {@code true} if at least one row matches
     */
    boolean existsBy(@NotNull ExistsSelect<E> query);

    /**
     * Counts all rows matching the query predicates.
     *
     * @param query sealed count query
     * @return number of matching rows
     */
    long countBy(@NotNull CountSelect<E> query);

    /**
     * Inserts one entity with an unset ID and populates the generated ID on the entity.
     *
     * @param entity non-null entity to insert
     */
    void insert(@NotNull E entity);

    /**
     * Inserts up to 200 entities in one statement and asserts the exact JDBC affected row count.
     *
     * @param entities non-empty list of up to 200 non-null entities
     */
    void insertListMax200(@NotEmpty @Size(max = 200) List<@NotNull E> entities);

    /**
     * Pre-validates all entities and inserts consecutive batches of up to 200 rows in the caller's
     * transaction, stopping at the first failure.
     *
     * @param entities non-empty list of non-null entities
     */
    void insertListSplit(@NotEmpty List<@NotNull E> entities);

    /**
     * Executes an update and asserts an exact match between the request expectation and the JDBC
     * update count.
     *
     * @param update sealed update specification with assignments, predicates, and expected row count
     */
    void updateBy(@NotNull ExpectedUpdate<E> update);
}
