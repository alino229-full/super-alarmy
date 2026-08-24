import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/app/providers.dart';

void main() {
  test('le secours ciel ouvre la confirmation terminale dédiée', () {
    expect(
      alarmNavigationPath('alarm-42', 'sky_override'),
      '/alarm/alarm-42/emergency?source=sky',
    );
  });

  test('une urgence explicite conserve son parcours normal', () {
    expect(
      alarmNavigationPath('alarm-42', 'emergency'),
      '/alarm/alarm-42/emergency',
    );
  });
}
