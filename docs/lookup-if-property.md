# `@LookupIfProperty` の使い方

`io.quarkus.arc.lookup.LookupIfProperty` は、実行時の設定値に応じて
`Instance<T>` によるプログラム的ルックアップの候補を絞り込む Quarkus ArC の機能です。
複数実装から使用する Bean を実行時に選ぶ場合に利用できます。

## 基本例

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
一方、`io.quarkus.arc.properties.IfBuildProperty` はビルド時の条件でBeanを有効化します。

- 実行環境ごとに同じ成果物の実装を切り替える: `@LookupIfProperty`
- 成果物のビルド時に不要なBeanを除外する: `@IfBuildProperty`

直接注入の曖昧性を解消する目的で `@LookupIfProperty` を使わないことが重要です。
実行時選択が不要なら、CDI qualifierや単一実装の直接注入の方が単純です。

## 参考資料

- [Quarkus CDI Reference: Declaratively Choose Beans That Can Be Obtained by Programmatic Lookup](https://quarkus.io/guides/cdi-reference#declaratively-choose-beans-that-can-be-obtained-by-programmatic-lookup)
- [Quarkus `LookupIfProperty` source](https://github.com/quarkusio/quarkus/blob/main/extensions/arc/runtime/src/main/java/io/quarkus/arc/lookup/LookupIfProperty.java)
