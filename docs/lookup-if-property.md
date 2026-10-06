# Quarkus ArC の利用履歴と `@LookupIfProperty`

この文書は、Quarkus の CDI コンテナである ArC がこのリポジトリでどのように使われているかと、
`io.quarkus.arc` パッケージの API を直接利用した履歴をまとめます。

ここでは次の2種類を区別します。

- `io.quarkus:quarkus-arc` 拡張によって提供される CDI の利用
- `io.quarkus.arc.*` のクラスやアノテーションの直接利用

アプリケーションコードで多用している `@ApplicationScoped`、`@Inject`、`@Produces`、
`Instance<T>` などは Jakarta CDI の API です。パッケージは `jakarta.*` ですが、実行時には
ArC がこれらを実装します。

## 現在の利用状況

`quarkus-arc` 拡張は初期コミットから `pom.xml` に含まれており、現在も CDI の基盤です。
たとえば現在のコードでは次の機能を使っています。

- `@ApplicationScoped` によるサービス、REST 実装、DynamoDB リポジトリの Bean 化
- コンストラクターへの `@Inject` による依存性注入
- `DynamoDbClientProducer` の `@Produces` による AWS SDK クライアントの生成
- リポジトリインターフェースを介したアプリケーションサービスへの注入

一方、現在の本番コードには `io.quarkus.arc.*` の直接 import はありません。
DynamoDB 実装だけになったため、実行時にリポジトリ実装を選択する必要がなくなり、
`@LookupIfProperty` を含む直接利用は削除されています。

## 利用履歴

| 時期 | 状態 | ArC に関する変更 |
| --- | --- | --- |
| 2022-06-13 | 初期実装 | `quarkus-arc` 拡張を導入。直接使う API は Jakarta CDI のアノテーションが中心 |
| 2026-03-15 | Redis と DynamoDB の併存 | `io.quarkus.arc.lookup.LookupIfProperty` を導入し、設定に応じた DynamoDB Bean のプログラム的ルックアップを実装 |
| 2026-03-15 | CDI の曖昧性を修正 | `@LookupIfProperty` だけでは直接注入の曖昧性を解消できなかったため、`@Typed`、producer、`Instance<T>` を組み合わせた |
| 2026-10-06 | DynamoDB に一本化 | PR #30 で Redis/Valkey と実装選択を削除。`@LookupIfProperty`、`@Typed`、選択用 producer も不要になった |

関連する変更は、[DynamoDB 対応の導入コミット](https://github.com/yuokada/quarkus-dynamo-todo-app/commit/61ea237714c3f9ed41f90eff97688a79338853a0)と
[Valkey 依存を削除した PR #30](https://github.com/yuokada/quarkus-dynamo-todo-app/pull/30)で確認できます。

### Redis と DynamoDB が併存していた時期

`app.repository.type` が `redis` または `dynamodb` のどちらかを示し、次の4クラスに
`@LookupIfProperty(name = "app.repository.type", stringValue = "dynamodb")` が付いていました。

- `DynamoDbClientProducer`
- `DynamoDbTodoRepository`
- `DynamoDbTodoAsyncRepository`
- `DynamoDbIncrementRepository`

代表的な形は次のとおりです。

```java
@ApplicationScoped
@LookupIfProperty(name = "app.repository.type", stringValue = "dynamodb")
@Typed(DynamoDbTodoRepository.class)
class DynamoDbTodoRepository implements TodoRepository {
    // ...
}
```

Redis 実装と DynamoDB 実装が同じリポジトリインターフェースを実装していたため、
サービスから `TodoRepository` を直接注入すると、Quarkus のビルド時 CDI 検証では候補が
複数あると判定されました。`@LookupIfProperty` は通常の型安全な注入候補を無効化するものでは
ないため、これだけでは `AmbiguousResolutionException` を防げません。

そこで当時は、次の3段階で実装を選択していました。

1. 各実装に Jakarta CDI の `@Typed(ConcreteClass.class)` を付け、リポジトリインターフェースを
   Bean type として公開しない。
2. `RepositoryProducer` に具象型の `Instance<T>` を注入し、`app.repository.type` に応じて
   Redis または DynamoDB の実装を取得する。
3. producer method が選択した実装を `TodoRepository` などのインターフェースとして公開する。

概念的には次のような構成です。

```java
@ApplicationScoped
class RepositoryProducer {
    @Inject
    Instance<DynamoDbTodoRepository> dynamoDbRepository;

    @Inject
    Instance<RedisTodoRepository> redisRepository;

    @ConfigProperty(name = "app.repository.type", defaultValue = "redis")
    String repositoryType;

    @Produces
    @ApplicationScoped
    TodoRepository todoRepository() {
        return repositoryType.equals("dynamodb")
                ? dynamoDbRepository.get()
                : redisRepository.get();
    }
}
```

この構成では、DynamoDB の具象 Bean を `Instance<T>` から取得するときに
`@LookupIfProperty` の条件が評価されます。Redis モードでは DynamoDB 用 Bean を選択せず、
DynamoDB クライアントの初期化も避ける意図がありました。

### DynamoDB への一本化後

PR #30 で Redis 実装と `app.repository.type` が削除され、各リポジトリインターフェースの実装は
DynamoDB の1つだけになりました。そのため次の仕組みも同時に削除されました。

- `RepositoryProducer` による実装選択
- DynamoDB クラスの `@LookupIfProperty`
- Redis/DynamoDB 実装の `@Typed`
- 具象型を対象とした `Instance<T>` ルックアップ

現在は DynamoDB リポジトリがインターフェースを通常の Bean type として公開し、サービスが
そのインターフェースを直接注入します。実装が1つなら、この形の方が単純です。

## このリポジトリで確認できた `io.quarkus.arc` API

Git 履歴全体を `io.quarkus.arc` の直接参照で調査した結果は次のとおりです。

| API | アプリケーションでの利用 | 現在 |
| --- | --- | --- |
| `io.quarkus.arc.lookup.LookupIfProperty` | 2026-03-15からPR #30まで、上記4クラスで利用 | 未使用 |
| `io.quarkus.arc.lookup.LookupUnlessProperty` | 利用実績なし。この文書の一般例でのみ説明 | 未使用 |
| `io.quarkus.arc.properties.IfBuildProperty` | 利用実績なし。比較対象としてのみ説明 | 未使用 |
| その他の `io.quarkus.arc.*` API | 直接利用の履歴なし | 未使用 |

`@Typed` はこの設計で重要でしたが、`io.quarkus.arc` ではなく
`jakarta.enterprise.inject.Typed` に属する Jakarta CDI API です。同様に `Instance<T>` も
`jakarta.enterprise.inject.Instance` です。

## `@LookupIfProperty` の基本

`io.quarkus.arc.lookup.LookupIfProperty` は、実行時の設定値に応じて
`Instance<T>` によるプログラム的ルックアップの候補を絞り込む ArC の機能です。
複数実装から使用する Bean を実行時に選ぶ場合に利用できます。

次の例では、`storage.type=dynamodb` の場合だけ `DynamoDbStorage` が候補になります。
それ以外、または設定がない場合は `InMemoryStorage` が候補になります。

```java
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import io.quarkus.arc.lookup.LookupIfProperty;
import io.quarkus.arc.lookup.LookupUnlessProperty;

interface Storage {
    String name();
}

@ApplicationScoped
@LookupIfProperty(name = "storage.type", stringValue = "dynamodb")
class DynamoDbStorage implements Storage {
    public String name() {
        return "dynamodb";
    }
}

@ApplicationScoped
@LookupUnlessProperty(
        name = "storage.type",
        stringValue = "dynamodb",
        lookupIfMissing = true)
class InMemoryStorage implements Storage {
    public String name() {
        return "in-memory";
    }
}

@ApplicationScoped
class StorageClient {
    private final Instance<Storage> storage;

    @Inject
    StorageClient(Instance<Storage> storage) {
        this.storage = storage;
    }

    String selectedStorage() {
        return storage.get().name();
    }
}
```

```properties
storage.type=dynamodb
```

重要なのは、`Storage` を直接 `@Inject` せず、`Instance<Storage>` を注入することです。
この条件は通常の型安全な注入ではなく、プログラム的ルックアップに対して評価されます。

## 主な属性

| 属性 | 説明 |
| --- | --- |
| `name` | 確認する実行時設定のキー |
| `stringValue` | 期待する文字列 |
| `lookupIfMissing` | 設定が存在しない場合も候補に含めるか。既定値は `false` |
| `match` | 比較方法。既定値は完全一致の `StringValueMatch.EQ` |

正規表現を使う場合は `StringValueMatch.REGEX` を指定します。

```java
@LookupIfProperty(
        name = "service.version",
        stringValue = "^1\\.\\d+\\.\\d+$",
        match = StringValueMatch.REGEX)
```

## 利用時のポイント

- `@LookupIfProperty` と `@LookupUnlessProperty` はクラス、producer method、producer fieldに付与できます。
- 両アノテーションは繰り返し指定でき、複数条件はすべて満たす必要があります。
- `Instance#get()` の候補が0件なら `UnsatisfiedResolutionException`、複数なら
  `AmbiguousResolutionException` になります。必要に応じて `isResolvable()` を先に確認します。
- 設定値は既定では文字列の完全一致です。大文字・小文字や余分な空白にも注意します。
- フォールバック実装を用意する場合は、設定欠落時の挙動を
  `lookupIfMissing` で明示すると安全です。

## `@IfBuildProperty` との違い

`@LookupIfProperty` は実行時設定を使い、プログラム的ルックアップの候補を選びます。
一方、`io.quarkus.arc.properties.IfBuildProperty` はビルド時の条件で Bean を有効化します。

- 実行環境ごとに同じ成果物の実装を切り替える: `@LookupIfProperty`
- 成果物のビルド時に不要な Bean を除外する: `@IfBuildProperty`

直接注入の曖昧性を解消する目的で `@LookupIfProperty` を使わないことが重要です。
実行時選択が不要なら、CDI qualifier や単一実装の直接注入の方が単純です。

## この履歴から得られる指針

- `@LookupIfProperty` は Bean の存在そのものではなく、プログラム的ルックアップの候補を制御する。
- 通常の注入に同じ型の Bean が複数ある場合は、qualifier、`@Typed`、producer などで
  Bean type と注入先を明確にする。
- 実行時選択のためだけに仕組みを増やさず、実装が1つになった時点で直接注入へ戻す。
- 外部クライアントの遅延初期化が目的なら、Bean の生成時点と producer の依存関係も確認する。
- ビルド時に Bean 自体を除外したい場合は `@IfBuildProperty` など別の仕組みを検討する。

## 参考資料

- [Quarkus CDI Reference: Declaratively Choose Beans That Can Be Obtained by Programmatic Lookup](https://quarkus.io/guides/cdi-reference#declaratively-choose-beans-that-can-be-obtained-by-programmatic-lookup)
- [Quarkus `LookupIfProperty` source](https://github.com/quarkusio/quarkus/blob/main/extensions/arc/runtime/src/main/java/io/quarkus/arc/lookup/LookupIfProperty.java)
- [Jakarta CDI `Typed` API](https://jakarta.ee/specifications/cdi/4.1/apidocs/jakarta.enterprise.inject/jakarta/enterprise/inject/typed)
