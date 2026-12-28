/*
 * Sonar Flutter Plus - Enables analysis of Dart and Flutter projects into SonarQube.
 * Copyright © 2026 Sonar Flutter Plus contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package fr.insideapp.sonarqube.dart.lang.issues.flutter;

import fr.insideapp.sonarqube.dart.lang.antlr.AntlrContext;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class FlutterRulesScannerTest {

    private static List<String> scan(final String source) throws IOException {
        final byte[] bytes = source.getBytes(StandardCharsets.UTF_8);
        final AntlrContext context = AntlrContext.fromStreams(null, new ByteArrayInputStream(bytes),
                new ByteArrayInputStream(bytes), StandardCharsets.UTF_8);
        return new FlutterRulesScanner(10).scan(context.getRoot(), context.getStream()).stream()
                .map(finding -> finding.rule().key() + ":" + finding.line())
                .toList();
    }

    private static String state(final String members) {
        return "class _S extends State<Page> {\n" + members + "\n}\n";
    }

    private static String method(final String body) {
        return state("Future<void> load() async {\n" + body + "\n}");
    }

    private static String widget(final String expression) {
        return "class W extends StatelessWidget {\nWidget build(BuildContext context) =>\n"
                + expression + ";\n}\n";
    }

    @Test
    public void controller_whenNeverDisposed_thenReported() throws IOException {
        assertThat(scan(state("final _c = TextEditingController();"))).containsExactly("undisposed_controller:2");
        assertThat(scan(state("ScrollController _c = ScrollController()..addListener(f);")))
                .containsExactly("undisposed_controller:2");
        assertThat(scan(state("late AnimationController _c;\nvoid initState() {\n_c = AnimationController(vsync: this);\n}")))
                .containsExactly("undisposed_controller:2");
        assertThat(scan(state("FocusNode? _n;\nvoid f() { _n ??= FocusNode(); }")))
                .containsExactly("undisposed_controller:2");
    }

    @Test
    public void controller_whenDisposed_thenNotReported() throws IOException {
        final String field = "final _c = TextEditingController();\n";
        assertThat(scan(state(field + "void dispose() { _c.dispose(); super.dispose(); }"))).isEmpty();
        assertThat(scan(state(field + "void dispose() { for (final c in [_c]) { c.dispose(); } }"))).isEmpty();
        assertThat(scan(state(field + "void _release() { _c?.dispose(); }"))).isEmpty();
        assertThat(scan(state(field + "void _release() { _c..removeListener(f)..dispose(); }"
                + "void dispose() { _c; }"))).isEmpty();
    }

    @Test
    public void controller_whenNotOwnedByAState_thenNotReported() throws IOException {
        assertThat(scan(state("late TextEditingController _c;\nvoid initState() { _c = widget.controller; }"))).isEmpty();
        assertThat(scan("class Holder {\nfinal c = TextEditingController();\n}")).isEmpty();
        assertThat(scan(state("final _name = Text('x');"))).isEmpty();
    }

    @Test
    public void setState_whenAfterAwaitWithoutCheck_thenReported() throws IOException {
        assertThat(scan(method("await f();\nsetState(() {});"))).containsExactly("set_state_after_await:4");
        assertThat(scan(method("final x = await f();\nif (x) {\nsetState(() => y = x);\n}")))
                .containsExactly("set_state_after_await:5");
        assertThat(scan(method("await for (final x in s) {}\nthis.setState(() {});")))
                .containsExactly("set_state_after_await:4");
        assertThat(scan(state("Widget b() => Button(onTap: () async {\nawait f();\nsetState(() {});\n});")))
                .containsExactly("set_state_after_await:4");
    }

    @Test
    public void setState_whenMountedIsChecked_thenNotReported() throws IOException {
        assertThat(scan(method("await f();\nif (!mounted) return;\nsetState(() {});"))).isEmpty();
        assertThat(scan(method("await f();\nif (mounted) {\nsetState(() {});\n}"))).isEmpty();
        assertThat(scan(method("await f();\nif (!context.mounted) return;\nsetState(() {});"))).isEmpty();
    }

    @Test
    public void setState_whenNoAwaitComesFirst_thenNotReported() throws IOException {
        assertThat(scan(method("setState(() {});\nawait f();"))).isEmpty();
        assertThat(scan(method("if (a) {\nawait f();\nreturn;\n}\nsetState(() {});"))).isEmpty();
        assertThat(scan(method("if (a) {\nawait f();\n} else {\nsetState(() {});\n}"))).isEmpty();
        assertThat(scan(method("await f(() { setState(() {}); });"))).isEmpty();
        assertThat(scan(method("run(() async { await f(); });\nsetState(() {});"))).isEmpty();
    }

    @Test
    public void setState_whenInErrorHandlerOrFinally_thenReported() throws IOException {
        final String checked = "try {\nawait f();\nif (!mounted) return;\nsetState(() {});\n}";
        assertThat(scan(method(checked + " catch (e) {\nsetState(() {});\n}")))
                .containsExactly("set_state_after_await:8");
        assertThat(scan(method(checked + " finally {\nsetState(() {});\n}")))
                .containsExactly("set_state_after_await:8");
        assertThat(scan(method(checked + " catch (e) {\nif (mounted) setState(() {});\n}"))).isEmpty();
    }

    @Test
    public void setState_whenInSwitchCase_thenEachCaseStartsFresh() throws IOException {
        assertThat(scan(method("switch (a) {\ncase 1:\nawait f();\nbreak;\ncase 2:\nsetState(() {});\nbreak;\n}")))
                .isEmpty();
        assertThat(scan(method("switch (await f()) {\ncase 1:\nsetState(() {});\nbreak;\n}")))
                .containsExactly("set_state_after_await:5");
    }

    @Test
    public void asyncBuilder_whenSourceIsACall_thenReported() throws IOException {
        assertThat(scan(widget("FutureBuilder<int>(\nfuture: api.fetch(1),\nbuilder: b)")))
                .containsExactly("async_source_created_in_builder:4");
        assertThat(scan(widget("StreamBuilder(\nstream: db.collection('a').snapshots(),\nbuilder: b)")))
                .containsExactly("async_source_created_in_builder:4");
    }

    @Test
    public void asyncBuilder_whenSourceIsAValue_thenNotReported() throws IOException {
        assertThat(scan(widget("FutureBuilder(future: _items, builder: b)"))).isEmpty();
        assertThat(scan(widget("StreamBuilder(stream: bloc.stream, builder: b)"))).isEmpty();
        assertThat(scan(widget("StreamBuilder(stream: of(context).stream, builder: b)"))).isEmpty();
    }

    @Test
    public void shrinkWrap_whenNestedInScrollable_thenReported() throws IOException {
        assertThat(scan(widget("SingleChildScrollView(child: Column(children: [\nListView.builder(shrinkWrap: true)]))")))
                .containsExactly("nested_shrink_wrap:4");
        assertThat(scan(widget("ListView(children: [\nGridView.count(crossAxisCount: 2, shrinkWrap: true)])")))
                .containsExactly("nested_shrink_wrap:4");
    }

    @Test
    public void shrinkWrap_whenNotNestedOrHorizontal_thenNotReported() throws IOException {
        assertThat(scan(widget("ListView(shrinkWrap: true)"))).isEmpty();
        assertThat(scan(widget("ListView(children: [ListView(shrinkWrap: false)])"))).isEmpty();
        assertThat(scan(widget("ListView(children: [ListView(shrinkWrap: true, scrollDirection: Axis.horizontal)])")))
                .isEmpty();
        assertThat(scan(widget("SingleChildScrollView(scrollDirection: Axis.horizontal, child: ListView(shrinkWrap: true))")))
                .isEmpty();
    }

    @Test
    public void build_whenLongerThanMaximum_thenReported() throws IOException {
        final String template = "class W extends StatelessWidget {\n@override\nWidget %s(BuildContext context) {%s\nreturn x;\n}\n}";
        assertThat(scan(String.format(template, "build", "\n".repeat(8)))).containsExactly("large_build_method:3");
        assertThat(scan(String.format(template, "build", "\n".repeat(7)))).isEmpty();
        assertThat(scan(String.format(template, "other", "\n".repeat(20)))).isEmpty();
    }

    @Test
    public void finding_whenLineIsSuppressed_thenNotReported() throws IOException {
        assertThat(scan(method("await f();\nsetState(() {}); // NOSONAR"))).isEmpty();
        assertThat(scan(method("await f();\nsetState(() {}); // ignore: set_state_after_await"))).isEmpty();
        assertThat(scan(method("await f();\nsetState(() {}); // refresh"))).hasSize(1);
    }

    @Test
    public void scan_whenCodeIsBroken_thenDoesNotFail() throws IOException {
        final String valid = method("try { await f(); } catch (e) { setState(() {}); }")
                + widget("ListView(children: [FutureBuilder(future: f())])");
        for (int end = 0; end < valid.length(); end += 3) {
            assertThat(scan(valid.substring(0, end))).isNotNull();
        }
    }
}
