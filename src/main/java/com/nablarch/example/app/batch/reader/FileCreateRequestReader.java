package com.nablarch.example.app.batch.reader;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import com.nablarch.example.app.entity.FileCreateRequest;
import nablarch.common.dao.DeferredEntityList;
import nablarch.common.dao.UniversalDao;
import nablarch.core.db.connection.AppDbConnection;
import nablarch.core.db.statement.SqlPStatement;
import nablarch.core.db.transaction.SimpleDbTransactionExecutor;
import nablarch.core.db.transaction.SimpleDbTransactionManager;
import nablarch.core.log.Logger;
import nablarch.core.log.LoggerManager;
import nablarch.core.message.ApplicationException;
import nablarch.core.repository.SystemRepository;
import nablarch.core.util.annotation.Published;
import nablarch.fw.DataReader;
import nablarch.fw.ExecutionContext;

public class FileCreateRequestReader implements DataReader<FileCreateRequest> {

    /** ロガー */
    private static final Logger LOGGER = LoggerManager.get(FileCreateRequestReader.class);

    /** 参照結果レコードのイテレータ */
    private final Iterator<FileCreateRequest> records;

    /** ファイル生成リクエストのリスト */
    private final DeferredEntityList<FileCreateRequest> instance;

    /** プロセスID(UUIDより生成する) */
    private static final String PROCESS_ID = UUID.randomUUID()
                                                 .toString();

    /** yyyyMMdd.pdf形式のファイル名パターン */
    private static final Pattern PDF_PATTERN = Pattern.compile("^\\d{8}\\.pdf$");

    /** 除外したファイル名リスト */
    private final List<String> excludedFiles = new ArrayList<>();

    /** 除外したファイル件数 */
    private int excludedFileCount = 0;

    /**
     * コンストラクタ。
     *
     * @throws ApplicationException 処理対象のファイル生成リクエストが存在しない場合
     */
    @Published
    public FileCreateRequestReader() {
        markUnprocessedData();
        instance = (DeferredEntityList<FileCreateRequest>)
                UniversalDao.defer()
                            .findAllBySqlFile(FileCreateRequest.class, "GET_MISHORI_FILE_INFO",
                                    new Object[] {PROCESS_ID});
        // ファイル名形式でフィルタ
        List<FileCreateRequest> filtered = new ArrayList<>();
        for (FileCreateRequest req : instance) {
            if (PDF_PATTERN.matcher(req.getFileName()).matches()) {
                filtered.add(req);
            } else {
                excludedFiles.add(req.getFileName());
                excludedFileCount++;
            }
        }
        records = filtered.iterator();
        if (!records.hasNext()) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.logDebug("登録対象ファイルなし。");
            }
        }
    }

    public List<String> getExcludedFiles() {
        return excludedFiles;
    }

    public int getExcludedFileCount() {
        return excludedFileCount;
    }

    /**
     * 未処理のデータをマーク(悲観ロック)し、他のプロセスで処理されないようにする。
     */
    private static void markUnprocessedData() {
        final SimpleDbTransactionManager myTran = SystemRepository.get("myTran");
        new SimpleDbTransactionExecutor<Void>(myTran) {
            @Override
            public Void execute(final AppDbConnection connection) {
                final SqlPStatement statement = connection.prepareStatementBySqlId(
                        FileCreateRequest.class.getName() + "#MARK_UNPROCESSED_DATA");
                statement.setString(1, PROCESS_ID);
                statement.executeUpdate();
                return null;
            }
        }.doTransaction();
    }

    @Override
    public synchronized FileCreateRequest read(ExecutionContext ctx) {
        return records.next();
    }

    @Override
    public synchronized boolean hasNext(ExecutionContext ctx) {
        return records.hasNext();
    }

    /**
     * リソース解放処理。<br>
     * <br>
     * 読み込み対象のリソースを解放する。
     * @param ctx コンテキスト
     */
    @Override
    public void close(ExecutionContext ctx) {
        if (instance != null) {
            instance.close();
        }
    }
}
