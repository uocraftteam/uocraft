package com.github.uocraftteam.uocraft.os.kernel;

import com.github.uocraftteam.uocraft.os.shell.Node;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The frames that run compound commands. */
final class Frames {
    private Frames() {
    }

    static Frame of(Node node, ShellState state, Io io) {
        return switch (node) {
            case Node.Simple simple -> new SimpleFrame(state, io, simple);
            case Node.Seq seq -> new SeqFrame(state, io, seq);
            case Node.AndOr andOr -> new AndOrFrame(state, io, andOr);
            case Node.Pipeline pipeline -> new PipelineFrame(state, io, pipeline);
            case Node.If conditional -> new IfFrame(state, io, conditional);
            case Node.While loop -> new WhileFrame(state, io, loop);
            case Node.For loop -> new ForFrame(state, io, loop);
            case Node.Group group -> group.subshell() ? new SubshellFrame(state, io, group.body()) : of(group.body(), state, io);
            case Node.Redirected redirected -> new RedirectedFrame(state, io, redirected);
            case Node.Case choice -> new CaseFrame(state, io, choice);
            case Node.Function function -> new DefineFrame(state, io, function);
        };
    }

    private static final class SeqFrame extends Frame {
        private final Node.Seq seq;
        private int next;

        SeqFrame(ShellState state, Io io, Node.Seq seq) {
            super(state, io);
            this.seq = seq;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (next == seq.items().size()) {
                task.finish(state.status);
                return 1;
            }
            Node.Item item = seq.items().get(next++);
            if (item.background()) {
                kernel.background(task, state, io, item);
                return 10;
            }
            task.push(of(item.node(), state, io));
            return 1;
        }
    }

    private static final class AndOrFrame extends Frame {
        private final Node.AndOr node;
        private int next;

        AndOrFrame(ShellState state, Io io, Node.AndOr node) {
            super(state, io);
            this.node = node;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (next == 0) {
                next = 1;
                task.push(of(node.first(), state, io));
                return 1;
            }
            while (next <= node.rest().size()) {
                Node.Link link = node.rest().get(next++ - 1);
                if (link.and() == (state.status == 0)) {
                    task.push(of(link.node(), state, io));
                    return 1;
                }
            }
            task.finish(state.status);
            return 1;
        }
    }

    private static final class PipelineFrame extends Frame {
        private final Node.Pipeline pipeline;
        private final List<Task> stages = new ArrayList<>();
        private @Nullable ShellState last;
        private boolean started;

        PipelineFrame(ShellState state, Io io, Node.Pipeline pipeline) {
            super(state, io);
            this.pipeline = pipeline;
        }

        @Override
        int step(Kernel kernel, Task task) {
            List<Node> nodes = pipeline.stages();
            if (!started) {
                started = true;
                if (nodes.size() == 1) {
                    task.push(of(nodes.getFirst(), state, io));
                    return 1;
                }
                kernel.checkTasks(task.process, nodes.size());
                Input input = io.in();
                Pipe previous = null;
                for (int i = 0; i < nodes.size(); i++) {
                    Pipe pipe = i + 1 < nodes.size() ? new Pipe() : null;
                    last = state.copy();
                    Task stage = new Task(task.process);
                    stage.readEnd = previous;
                    stage.writeEnd = pipe;
                    stage.push(of(nodes.get(i), last, new Io(input, pipe == null ? io.out() : pipe, io.err())));
                    stages.add(stage);
                    task.process.tasks.add(stage);
                    input = pipe;
                    previous = pipe;
                }
                return 5 * nodes.size();
            }
            if (!stages.stream().allMatch(Task::done)) {
                return BLOCKED;
            }
            task.process.tasks.removeAll(stages);
            int status = last == null ? state.status : last.status;
            task.finish(pipeline.negated() ? status == 0 ? 1 : 0 : status);
            return 1;
        }

        @Override
        void abort(Task task) {
            stages.forEach(stage -> stage.abort(130));
            task.process.tasks.removeAll(stages);
        }
    }

    private static final class IfFrame extends Frame {
        private final Node.If node;
        private int branch;
        private boolean tested;
        private boolean done;

        IfFrame(ShellState state, Io io, Node.If node) {
            super(state, io);
            this.node = node;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (done) {
                task.finish(state.status);
                return 1;
            }
            if (tested) {
                tested = false;
                if (state.status == 0) {
                    done = true;
                    task.push(of(node.branches().get(branch).body(), state, io));
                    return 1;
                }
                branch++;
            }
            if (branch < node.branches().size()) {
                tested = true;
                task.push(of(node.branches().get(branch).condition(), state, io));
            } else if (node.elseBody() != null) {
                done = true;
                task.push(of(node.elseBody(), state, io));
            } else {
                task.finish(0);
            }
            return 1;
        }
    }

    private static final class DefineFrame extends Frame {
        private final Node.Function function;

        DefineFrame(ShellState state, Io io, Node.Function function) {
            super(state, io);
            this.function = function;
        }

        @Override
        int step(Kernel kernel, Task task) {
            state.define(function.name(), function.body());
            task.finish(0);
            return 1;
        }
    }

    private static final class CaseFrame extends Frame {
        private final Node.Case node;
        private @Nullable List<List<String>> words;
        private boolean expanding;
        private boolean running;

        CaseFrame(ShellState state, Io io, Node.Case node) {
            super(state, io);
            this.node = node;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (running) {
                task.finish(state.status);
                return 1;
            }
            if (!expanding) {
                expanding = true;
                List<Expander.Item> items = new ArrayList<>();
                items.add(new Expander.Item(node.subject(), false));
                node.arms().forEach(arm -> arm.patterns()
                        .forEach(pattern -> items.add(new Expander.Item(pattern, false, true))));
                task.push(new Expander(state, io, items, results -> words = results));
                return 1;
            }
            running = true;
            String subject = words.getFirst().getFirst();
            int next = 1;
            for (Node.Arm arm : node.arms()) {
                boolean matches = false;
                for (int i = 0; i < arm.patterns().size(); i++) {
                    matches |= Glob.matches(words.get(next++).getFirst(), subject);
                }
                if (matches) {
                    state.status = 0;
                    task.push(of(arm.body(), state, io));
                    return 1 + subject.length() / 64;
                }
            }
            task.finish(0);
            return 1;
        }
    }

    /** A call to a function: it runs in the same shell, with its own parameters and local variables. */
    static final class FunctionFrame extends Frame {
        private final Node body;
        private final List<String> arguments;
        private final Map<String, @Nullable String> locals = new HashMap<>();
        private @Nullable List<String> callerParameters;
        /** Set by {@code return}. */
        @Nullable Integer returned;

        FunctionFrame(ShellState state, Io io, Node body, List<String> arguments) {
            super(state, io);
            this.body = body;
            this.arguments = arguments;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (callerParameters == null) {
                callerParameters = state.parameters;
                state.parameters = List.copyOf(arguments);
                task.push(of(body, state, io));
                return 2;
            }
            restore();
            task.finish(returned != null ? returned : state.status);
            return 1;
        }

        ShellState shell() {
            return state;
        }

        /** Remembers what a variable was before it became local. */
        void local(String name) {
            if (!locals.containsKey(name)) {
                locals.put(name, state.variable(name));
            }
        }

        private void restore() {
            locals.forEach((name, value) -> {
                if (value == null) {
                    state.unset(name);
                } else {
                    state.set(name, value);
                }
            });
            locals.clear();
            if (callerParameters != null) {
                state.parameters = callerParameters;
            }
        }

        @Override
        void abort(Task task) {
            restore();
        }
    }

    /** What {@code break} and {@code continue} look for. */
    abstract static class LoopFrame extends Frame {
        LoopFrame(ShellState state, Io io) {
            super(state, io);
        }

        /** Drops what is left of the current iteration. */
        abstract void restart();
    }

    private static final class WhileFrame extends LoopFrame {
        private final Node.While loop;
        private boolean tested;
        private boolean ran;
        private int result;

        WhileFrame(ShellState state, Io io, Node.While loop) {
            super(state, io);
            this.loop = loop;
        }

        @Override
        void restart() {
            tested = false;
            ran = true;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (ran) {
                ran = false;
                result = state.status;
            }
            if (!tested) {
                tested = true;
                task.push(of(loop.condition(), state, io));
            } else if ((state.status == 0) != loop.until()) {
                tested = false;
                ran = true;
                task.push(of(loop.body(), state, io));
            } else {
                task.finish(result);
            }
            return 1;
        }
    }

    private static final class ForFrame extends LoopFrame {
        private final Node.For loop;
        private @Nullable List<String> values;
        private int next;

        ForFrame(ShellState state, Io io, Node.For loop) {
            super(state, io);
            this.loop = loop;
        }

        @Override
        void restart() {
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (values == null) {
                if (loop.words() == null) {
                    values = state.parameters;
                } else {
                    state.status = 0;
                    task.push(new Expander(state, io,
                            loop.words().stream().map(word -> new Expander.Item(word, true)).toList(),
                            results -> values = results.stream().flatMap(List::stream).toList()));
                }
                return 1;
            }
            if (next < values.size()) {
                state.set(loop.variable(), values.get(next++));
                task.push(of(loop.body(), state, io));
            } else {
                task.finish(next == 0 ? 0 : state.status);
            }
            return 1;
        }
    }

    private static final class RedirectedFrame extends Frame {
        private final Node.Redirected node;
        private @Nullable List<List<String>> targets;
        private boolean running;
        private boolean expanding;

        RedirectedFrame(ShellState state, Io io, Node.Redirected node) {
            super(state, io);
            this.node = node;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (running) {
                task.finish(state.status);
                return 1;
            }
            if (!expanding) {
                expanding = true;
                task.push(new Expander(state, io, Redirects.words(node.redirects()), results -> targets = results));
                return 1;
            }
            running = true;
            Io redirected = Redirects.apply(kernel, state, io, node.redirects(), targets);
            if (redirected == null) {
                task.finish(1);
            } else {
                task.push(of(node.node(), state, redirected));
            }
            return 2;
        }
    }
}
