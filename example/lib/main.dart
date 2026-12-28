import 'package:flutter/material.dart';

void main() => runApp(const MaterialApp(home: GreetingPage()));

class GreetingPage extends StatefulWidget {
  const GreetingPage({super.key, this.load = _defaultGreeting});

  final Future<String> Function(String name) load;

  static Future<String> _defaultGreeting(String name) async => 'Hello $name';

  @override
  State<GreetingPage> createState() => _GreetingPageState();
}

class _GreetingPageState extends State<GreetingPage> {
  final _name = TextEditingController();
  String _greeting = '';

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  Future<void> _greet() async {
    final greeting = await widget.load(_name.text);
    if (!mounted) {
      return;
    }
    setState(() => _greeting = greeting);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: Column(
        children: [
          TextField(controller: _name),
          TextButton(onPressed: _greet, child: const Text('Greet')),
          Text(_greeting),
        ],
      ),
    );
  }
}
